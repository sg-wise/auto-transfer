package com.transferwise.autotransfer.client.manuallinker;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.linking.api.dto.ApiResponse;
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse;
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
import jakarta.annotation.Nonnull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Slf4j
@Service
public class ManualLinkerClient {

    public final static String GET_DOUBLE_APPROVAL_CHECK = "/api/validate/doubleApproval";

    private final WebClient manualLinkerWebClient;
    private final ServiceCallManager serviceCallManager;

    public ManualLinkerClient(@Qualifier("manualLinkerWebClient") WebClient manualLinkerWebClient,
        ServiceCallManager serviceCallManager) {
        this.manualLinkerWebClient = manualLinkerWebClient;
        this.serviceCallManager = serviceCallManager;
    }

    public Mono<ApiResponse<DoubleApprovalResponse>> checkDoubleApproval(
        @Nonnull Long bankTransactionId,
        @Nonnull Long linkableObjectId,
        @Nonnull LegacyLinkType linkType,
        @Nonnull Long reviewerFxId,
        @Nonnull String reviewerBackofficeId
    ) {
        return serviceCallManager.createServiceCall()
            .endpointName("getLinksForBankTransaction")
            .toContext()
            .execute(() -> manualLinkerWebClient.get()
                .uri(GET_DOUBLE_APPROVAL_CHECK, builder -> builder
                    .queryParam("bankTransactionId", bankTransactionId)
                    .queryParam("linkableObjectId", linkableObjectId)
                    .queryParam("linkType", linkType.name())
                    .queryParam("reviewerId", reviewerFxId)
                    .queryParam("reviewerBackofficeId", reviewerBackofficeId)
                    .build()
                )
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<DoubleApprovalResponse>>() {}));
    }
}
