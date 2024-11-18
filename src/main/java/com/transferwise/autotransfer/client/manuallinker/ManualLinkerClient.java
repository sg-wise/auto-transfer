package com.transferwise.autotransfer.client.manuallinker;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.linking.api.dto.ApiResponse;
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse;
import com.wise.linkstate.interfaces.legacy.LegacyLinkType;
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

    public Mono<ApiResponse<DoubleApprovalResponse>> checkDoubleApproval(Long bankTransactionId, Long linkableObjectId, LegacyLinkType linkType, Long ReviewerId) {
        return serviceCallManager.createServiceCall()
            .endpointName("getLinksForBankTransaction")
            .toContext()
            .execute(() -> manualLinkerWebClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path(GET_DOUBLE_APPROVAL_CHECK)
                    .queryParam("bankTransactionId", bankTransactionId)
                    .queryParam("linkableObjectId", linkableObjectId)
                    .queryParam("linkType", linkType.name())
                    .queryParam("reviewerId", ReviewerId)
                    .build())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<ApiResponse<DoubleApprovalResponse>>() {}));
    }
}
