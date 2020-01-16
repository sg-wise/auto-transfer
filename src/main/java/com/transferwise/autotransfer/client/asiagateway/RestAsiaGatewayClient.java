package com.transferwise.autotransfer.client.asiagateway;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
public class RestAsiaGatewayClient implements AsiaGatewayClient {

    private static final String GET_ACCOUNT_URL = "/v1/accounts/{profileId}/excess-money-account";

    private final RestTemplate asiaGatewayRestTemplate;

    public RestAsiaGatewayClient(@Qualifier("asiaGatewayRestTemplate") RestTemplate asiaGatewayRestTemplate) {
        this.asiaGatewayRestTemplate = asiaGatewayRestTemplate;
    }

    // Returns the excess money account when it exists. Returns null otherwise.
    public ExcessMoneyAccountModel getExcessMoneyAccount(Long profileId) {
        log.info("Getting excess money account for profile {}", profileId);
        try {
            ResponseEntity<ExcessMoneyAccountModel> response = asiaGatewayRestTemplate.getForEntity(
                    GET_ACCOUNT_URL,
                    ExcessMoneyAccountModel.class,
                    profileId);
            if (response.getStatusCode().equals(HttpStatus.NOT_FOUND))
                return null;
            return response.getBody();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().equals(HttpStatus.NOT_FOUND))
                return null;

            throw new AsiaGatewayClientException(e);
        } catch (Exception e) {
            throw new AsiaGatewayClientException(e);
        }
    }
}