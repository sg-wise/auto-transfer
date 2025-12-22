package com.transferwise.autotransfer.client.approvedsender;

import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.transferwise.common.servicecomms.ServiceCallManager;
import jakarta.annotation.Nonnull;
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
	public Boolean saveApprovedSender(
        @Nonnull Long transactionId,
        @Nonnull Long transferId,
        @Nonnull Actor.BackofficeActor reviewer
    ) {
		return serviceCallManager.createServiceCall()
            .endpointName("approvedSender.save")
            .asIdempotent(true)
            .toContext()
            .execute(() -> approvedSenderWebClient.post()
                    .uri(builder -> builder.path("/v1/linking/save")
                            .queryParam("transactionId", transactionId)
                            .queryParam("transferId", transferId)
                            .queryParam("reviewerBoId", reviewer.backofficeId())
                        .build()
                    )
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .bodyToMono(Boolean.class)
            )
            .block();
	}
}
