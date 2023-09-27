package com.transferwise.autotransfer.client.capability;

import com.transferwise.profile.interfaces.Profile;
import com.wise.capability.hub.client.sync.CapabilityHubClient;
import com.wise.capability.hub.interfaces.v1.CapabilitiesRegister;
import com.wise.capability.hub.interfaces.v1.capability.Outcome;
import com.wise.capability.hub.interfaces.v1.subject.IdentityType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientException;

@Slf4j
@RequiredArgsConstructor
@Component
public class RestCapabilityClient implements CapabilityClient {

    private final CapabilityHubClient capabilityHubClient;

    private static final boolean DEFAULT_DEPOSIT_TO_BALANCE_ON_ERROR = true;

    @Override
    public boolean isCapabilityPermittedDepositToBalance(Profile profile) {
        try {
            return capabilityHubClient.getCapabilityOutcomeByNameAndSubject(
                    CapabilitiesRegister.WISE_PLATFORM_AUTOMATED_CREDIT_TO_BALANCE,
                    IdentityType.PROFILE,
                    String.valueOf(profile.getId())
                ).blockOptional()
                .map(capabilityOutcome -> Outcome.ALLOW.name().equals(capabilityOutcome.getOutcome()))
                .orElse(DEFAULT_DEPOSIT_TO_BALANCE_ON_ERROR);
        } catch (WebClientException ex) {
            log.warn("[CapabilityHub] An error occurred while requesting capability {} - user #{}, profile #{}",
                CapabilitiesRegister.WISE_PLATFORM_AUTOMATED_CREDIT_TO_BALANCE,
                profile.getUserId(),
                profile.getId());
            return DEFAULT_DEPOSIT_TO_BALANCE_ON_ERROR;
        }
    }
}
