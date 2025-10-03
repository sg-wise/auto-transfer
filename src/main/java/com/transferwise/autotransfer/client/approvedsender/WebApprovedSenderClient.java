package com.transferwise.autotransfer.client.approvedsender;

import com.transferwise.common.servicecomms.ServiceCallManager;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

@Service
@RequiredArgsConstructor
public class WebApprovedSenderClient implements ApprovedSenderClient {

	private final WebClient approvedSenderWebClient;
	private final ServiceCallManager serviceCallManager;

	@Override
	public Boolean saveApprovedSender(@NonNull Long transactionId,
                                      @NonNull Long transferId,
                                      Long reviewerId,
                                      String reviewerBoId) {
		return serviceCallManager.createServiceCall()
				.endpointName("approvedSender.save")
				.asIdempotent(true)
				.toContext()
				.execute(() -> approvedSenderWebClient.post()
						.uri(builder -> builder.path("/v1/linking/save")
								.queryParam("transactionId", transactionId)
								.queryParam("transferId", transferId)
								.queryParam("reviewerId", reviewerId)
								.queryParam("reviewerBoId", reviewerBoId).build())
						.accept(MediaType.APPLICATION_JSON)
						.retrieve()
						.bodyToMono(Boolean.class)).block();
	}
}
