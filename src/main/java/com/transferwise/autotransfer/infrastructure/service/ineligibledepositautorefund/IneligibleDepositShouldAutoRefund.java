package com.transferwise.autotransfer.infrastructure.service.ineligibledepositautorefund;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.ineligibledeposit.IIneligibleDepositChecker;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Component
public class IneligibleDepositShouldAutoRefund {

    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final List<IIneligibleDepositChecker> ineligibleDepositCheckers;

    public boolean isIneligibleForDepositIntoBalance(DepositEvent depositEvent) {
        Long recipientProfileId = depositEvent.getProfileId();
        Profile profile;
        try {
            profile = profileClient.getProfileById(recipientProfileId);
        } catch (Exception e) {
            log.error("Error while getting profile for profileId {}", recipientProfileId, e);
            return true; // profile is checked again at task level
        }
        if (profile == null) {
            log.info("[isIneligibleForReceive] NOT STARTING - profile: {} cannot be found", recipientProfileId);
            return false;
        }
        var depositEligibilityCheckerOptional = ineligibleDepositCheckers.stream()
            .filter(checker -> checker.handles(profile)).findFirst();
        if (depositEligibilityCheckerOptional.isEmpty()) {
            return false;
        }
        var depositEligibilityChecker = depositEligibilityCheckerOptional.get();
        return depositEligibilityChecker.isIneligibleDeposit(depositEvent);
    }
}
