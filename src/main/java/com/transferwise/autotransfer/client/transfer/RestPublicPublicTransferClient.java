package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.model.Transfer;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestPublicPublicTransferClient implements PublicTransferClient {

    private static final String CREATE_TRANSFER_ENDPOINT = "/internal/v2/transfers/";
    private static final String CREATE_TRANSFER_ATTRIBUTE_ENDPOINT = "/v2/transfers/{transferId}/attributes";
    private static final String IDEMPOTENCE_UUID_HEADER_FIELD = "X-idempotence-uuid";
    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

    @Qualifier("publicTransferWebClient")
    private final WebClient webClient;
    private final ServiceCallManager serviceCallManager;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public Long createTransfer(
            QuoteClient.QuoteResponse quoteResponse,
            Recipient recipient,
            Long userId,
            UUID idempotenceId) {
        return createTransfer(
                createTransferCommand(quoteResponse, recipient, userId),
                idempotenceId)
                .getId();
    }

    @Override
    public Transfer createTransfer(
            QuoteClient.QuoteResponse quoteResponse,
            Long recipientId,
            Long userId,
            String paymentReference,
            String paymentReferenceExplanation,
            List<TransferAttribute> attributes,
            UUID idempotenceId) {
        var transfer = createTransfer(
                createTransferCommand(
                        quoteResponse,
                        recipientId,
                        userId,
                        paymentReference,
                        paymentReferenceExplanation,
                        attributes),
                idempotenceId
        );
        return transfer == null ? null : Transfer.builder()
            .id(transfer.getId())
            .payinSessionId(transfer.getPayinSessionId())
            .build();
    }

    @Override
    public PublicTransferDto createTransfer(TransferCreationCommand transferCreationCommand, UUID idempotenceId) {
        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .endpointName("PublicTransferClient.createTransfer")
            .asIdempotent(false)
            .toContext()
            .execute(
                () -> webClient.post()
                    .uri(CREATE_TRANSFER_ENDPOINT)
                    .bodyValue(transferCreationCommand)
                    .headers(headers -> {
                        if (idempotenceId != null) {
                            headers.set(IDEMPOTENCE_UUID_HEADER_FIELD, idempotenceId.toString());
                        }
                    })
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(PublicTransferDto.class)
                    .onErrorMap(TransferClientException::new)
                    .blockOptional()
                    .orElse(null)
            );
    }

    @Override
    public TransferAttributeDto createTransferAttribute(@NonNull Long transferId, @NonNull TransferAttributeType attributeType, @NonNull TransferAttributeValue attributeValue) {
        var attribute =
            TransferAttributeDto.builder()
                .transferId(transferId)
                .type(attributeType.name())
                .value(attributeValue.name())
                .active(true)
                .build();

        return serviceCallManager.createServiceCall()
            .timeout(TIMEOUT)
            .endpointName("PublicTransferClient.createTransferAttribute")
            .asIdempotent(false)
            .toContext()
            .execute(
                () -> webClient.post().uri(CREATE_TRANSFER_ATTRIBUTE_ENDPOINT, transferId)
                    .bodyValue(attribute)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(TransferAttributeDto.class)
                    .onErrorMap(TransferClientException::new)
                    .blockOptional()
                    .orElse(null)
            );
    }

    private TransferCreationCommand createTransferCommand(
            QuoteClient.QuoteResponse quoteResponse,
            Recipient recipient,
            Long userId) {
        // TODO: Check if there is a pending transfer which we can reuse

        TransferCreationCommand transferCreationCommand = createTransferCommand(
                quoteResponse,
                recipient.getId(),
                userId,
                "auto-transfer",
                "",
                Collections.emptyList());
        transferCreationCommand.setTransferMetadata(getTransferMetadata(recipient));
        return transferCreationCommand;
    }

    private TransferCreationCommand createTransferCommand(
            QuoteClient.QuoteResponse quoteResponse,
            Long recipientId,
            Long userId,
            String paymentReference,
            String paymentReferenceExplanation,
            List<TransferAttribute> attributes) {
        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setPaymentReference(paymentReference);
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setQuoteUuid(quoteResponse.getId());
        transferCreationCommand.setUserId(userId);
        transferCreationCommand.setTransferAttributes(attributes);
        transferCreationCommand.setTransferMetadata(getTransferMetadata(paymentReferenceExplanation));

        return transferCreationCommand;
    }


    private TransferMetadata getTransferMetadata(Recipient recipient) {
        String transferPurpose = recipient.getReceiverType() == Recipient.ReceiverType.PRIVATE ?
                DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT : DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT;

        TransferMetadata transferMetadata = getTransferMetadata("Incoming balance deposit Auto Transfer");
        transferMetadata.setTransferPurposes(transferPurpose);
        transferMetadata.setClientId("auto-transfer");
        transferMetadata.setTransferPurposes(buildTransferPurposeForRecipient(recipient));
        return transferMetadata;
    }

    private TransferMetadata getTransferMetadata(String paymentReferenceExplanation) {
        TransferMetadata transferMetadata = new TransferMetadata();
        transferMetadata.setClientId("auto-transfer");
        transferMetadata.setPaymentReferenceExplanation(paymentReferenceExplanation);
        return transferMetadata;
    }

    private String buildTransferPurposeForRecipient(Recipient recipient) {
        TransferPurpose transferPurpose = recipient.getReceiverType() == Recipient.ReceiverType.PRIVATE ?
                new TransferPurpose(DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT) : new TransferPurpose(DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT);
        return jsonConverter.fromObject(Collections.singleton(transferPurpose));
    }
}
