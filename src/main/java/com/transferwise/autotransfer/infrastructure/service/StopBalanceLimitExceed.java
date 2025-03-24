package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Slf4j
@Component
public class StopBalanceLimitExceed {
    private final GetExcessMoney getExcessMoney;
    private final JapanVerificationServiceClientV2 japanVerificationServiceClientV2;

    public StopBalanceLimitExceed(GetExcessMoney getExcessMoney, JapanVerificationServiceClientV2 japanVerificationServiceClientV2) {
        this.getExcessMoney = getExcessMoney;
        this.japanVerificationServiceClientV2 = japanVerificationServiceClientV2;
    }

    public void execute(Long profileId) {
        log.info("[StopBalanceLimitExceed] stopping balance limit excess for profile {}", profileId);
        japanVerificationServiceClientV2.stopBalanceLimitExcessesForProfile(profileId).block();
    }

    public boolean shouldStop(Long profileId) {
        log.info("[StopBalanceLimitExceed] deciding if we should stop balance limit exceed for profile {}", profileId);
        boolean shouldStop = false;
        // Ordering is intentional - we should call JVS to weed out unintentional calls to profile, balance & rate in getExcessMoney
        Optional<BalanceLimitExcess> maybeBalanceLimitExcess = japanVerificationServiceClientV2.getActiveBalanceLimitExcessForProfile(profileId).blockOptional();
        log.info("[StopBalanceLimitExceed] profile {} {} balance limit excess", profileId, maybeBalanceLimitExcess.isPresent() ? "has" : "does not have");
        if (maybeBalanceLimitExcess.isEmpty()) return shouldStop;

        // We stop when there is no excess money
        shouldStop = !getExcessMoney.exists(profileId);
        log.info("[StopBalanceLimitExceed] should stop: {} for profile {}", shouldStop, profileId);
        return shouldStop;
    }
}
