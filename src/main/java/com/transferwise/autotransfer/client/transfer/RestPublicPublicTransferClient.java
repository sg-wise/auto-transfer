package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.ninjas.interfaces.Recipient;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestPublicPublicTransferClient implements PublicTransferClient {

    private final RestTemplate publicTransferRestTemplate;
    private final JsonConverter jsonConverter;

    private static final String CREATE_TRANSFER_ENDPOINT = "/internal/v2/transfers/";
    private static final String CREATE_TRANSFER_ATTRIBUTE_ENDPOINT = "/v2/transfers/{transferId}/attributes";
    private static final String IDEMPOTENCE_UUID_HEADER_FIELD = "X-idempotence-uuid";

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
    public Long createTransfer(
            QuoteClient.QuoteResponse quoteResponse,
            Long recipientId,
            Long userId,
            String paymentReference,
            String paymentReferenceExplanation,
            List<TransferAttribute> attributes,
            UUID idempotenceId) {

        return createTransfer(
                createTransferCommand(
                        quoteResponse,
                        recipientId,
                        userId,
                        paymentReference,
                        paymentReferenceExplanation,
                        attributes),
                idempotenceId
        ).getId();
    }

    @Override
    public PublicTransferDto createTransfer(TransferCreationCommand transferCreationCommand, UUID idempotenceId) {
        try {
            var headers = new HttpHeaders();
            if (idempotenceId != null) {
                headers.add(IDEMPOTENCE_UUID_HEADER_FIELD, idempotenceId.toString());
            }

            return publicTransferRestTemplate.postForEntity(
                    CREATE_TRANSFER_ENDPOINT,
                    new HttpEntity<>(transferCreationCommand, headers),
                    PublicTransferDto.class
            ).getBody();
        } catch (Exception e) {
            log.info("Transfer attribute creation failed : {}", e.getLocalizedMessage(), e);
            throw new TransferClientException(e);
        }
    }

    @Override
    public TransferAttributeDto createTransferAttribute(@NonNull Long transferId, @NonNull TransferAttributeType attributeType, @NonNull TransferAttributeValue attributeValue) {
        try {
            TransferAttributeDto attribute =
                    TransferAttributeDto.builder()
                            .transferId(transferId)
                            .type(attributeType.name())
                            .value(attributeValue.name())
                            .active(true)
                            .build();
            return publicTransferRestTemplate.postForEntity(
                    CREATE_TRANSFER_ATTRIBUTE_ENDPOINT,
                    attribute,
                    TransferAttributeDto.class,
                    transferId.toString()
            ).getBody();
        } catch (Exception e) {
            log.info("Transfer attribute creation failed : {}", e.getLocalizedMessage(), e);
            throw new TransferClientException(e);
        }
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
        transferMetadata.setUserAccountPurpose(transferPurpose);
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
