package com.transferwise.autotransfer.client.bankdetailspayment;

import com.transferwise.bankdetails.payment.api.command.CreatePaymentReturnCommand;
import com.transferwise.bankdetails.payment.api.dto.PaymentReturn;
import com.transferwise.bankdetails.payment.api.dto.ReturnReason;
import com.transferwise.common.servicecomms.ServiceCallManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Optional;

@Slf4j
public class RestBankDetailsPaymentClient implements BankDetailsPaymentClient {
    private final ServiceCallManager serviceCallManager;
    private final WebClient webClient;

    public RestBankDetailsPaymentClient(ServiceCallManager serviceCallManager, WebClient webClient) {
        this.serviceCallManager = serviceCallManager;
        this.webClient = webClient;
    }

    public Optional<PaymentReturn> createPaymentReturn(String paymentId, Long profileId) {
        CreatePaymentReturnCommand command = new CreatePaymentReturnCommand(profileId, ReturnReason.REGULATORY, null);

        return serviceCallManager.createServiceCall()
            .endpointName("createPaymentReturn")
            .asIdempotent(true)
            .perTryTimeout(Duration.ofSeconds(1))
            .timeout(Duration.ofSeconds(3))
            .toContext()
            .execute(() ->
                webClient.post()
                    .uri("/v1/payments/{paymentId}/returns", paymentId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(command)
                    .retrieve()
                    .bodyToMono(PaymentReturn.class)
                    .onErrorResume(
                        t -> t instanceof WebClientResponseException.NotFound,
                        t -> {
                            log.error("Payment return failed because payment {} could not be found", paymentId, t);
                            return Mono.empty();
                        })
                    .onErrorResume(
                        t -> t instanceof WebClientResponseException.BadRequest,
                        t -> {
                            log.error("Payment return failed because payment {} could not be found", paymentId, t);
                            return Mono.error(t);
                        }
                    )
                    .blockOptional()
            );
    }
}
