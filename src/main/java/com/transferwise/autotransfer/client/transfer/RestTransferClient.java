package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.model.Transfer;
import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.transfer.api.CancelInitiatedMessage;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@RequiredArgsConstructor
public class RestTransferClient implements TransferClient {

	private static final String TRANSFER_CANCELLATION_ENDPOINT = "/v2/event/TransferService.in.cancelInitiated";
	private static final String FIND_TRANSFER_BY_ID = "/v2/transfers/{transferId}";
	private static final Duration TIMEOUT = Duration.ofSeconds(6);
	private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

	@Qualifier("transferWebClient")
	private final WebClient webClient;
	private final ServiceCallManager serviceCallManager;

	@Override
	// todo: check with Janos, if calling this sync endpoint is needed or can this be a kafka msg.
	public TransferStateChangeEvent cancelTransfer(Long transferId) {
		var payload = CancelInitiatedMessage.builder()
				.transferId(transferId)
				.actor("auto-transfer")
				.refundRecipientId(null)
				.stateChangeReason(null) // ?
				.build();

		return serviceCallManager.createServiceCall()
				.timeout(TIMEOUT)
				.endpointName("TransferClient.cancelTransfer")
				.asIdempotent(false)
				.toContext()
				.execute(
						() -> webClient.put().uri(TRANSFER_CANCELLATION_ENDPOINT)
								.bodyValue(payload)
								.accept(MediaType.APPLICATION_JSON)
								.retrieve()
								.bodyToMono(TransferStateChangeEvent.class)
								.blockOptional()
								.orElse(null)
				);
	}

	@Override
	public Optional<Transfer> findForFunding(Long transferId) {
		return findById(transferId).map(RestTransferClient::toTransfer);
	}

	private static Transfer toTransfer(TransferDto transfer) {
		return Transfer.builder()
				.id(transfer.getId())
				.profileId(transfer.getProfileId())
				.state(transfer.getState())
				.payinSessionId(transfer.getPayinSessionId())
				.build();
	}

	@Override
	public Optional<TransferDto> findById(Long transferId) {
		return serviceCallManager.createServiceCall()
				.timeout(TIMEOUT)
				.perTryTimeout(PER_TRY_TIMEOUT)
				.asIdempotent(true)
				.endpointName("TransferClient.findById")
				.toContext()
				.execute(
						() -> webClient.get().uri(FIND_TRANSFER_BY_ID, transferId)
								.accept(MediaType.APPLICATION_JSON)
								.retrieve()
								.onStatus(HttpStatus.NOT_FOUND::equals, clientResponse -> Mono.empty())
								.bodyToMono(TransferDto.class)
								.blockOptional()
				);
	}
}
