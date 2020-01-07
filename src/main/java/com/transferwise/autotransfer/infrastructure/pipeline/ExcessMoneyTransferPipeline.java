package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import java.util.UUID;

@Slf4j
public class ExcessMoneyTransferPipeline implements AutoTransferPipeline<StepEvent> {
    @Autowired
    @Qualifier("cached")
    ProfileClient profileClient;

    private static final String SINGAPORE_ISO3CODE = "SGP";

    @Override
    public void process(StepEvent event, UUID transferId) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, transferId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID transferId) {
        if (!isSingaporeProfile(event.getProfileId()))
            return;

        log.info("[EXCESS MONEY] Received event for transfer " + transferId + " and profile " + event.getProfileId());
    }

    public boolean isSingaporeProfile(Long profileId) {
        try {
            Profile profile = profileClient.getProfileById(profileId);
            return profile != null && profile.getAddress() != null
                    && SINGAPORE_ISO3CODE.equalsIgnoreCase(profile.getAddress().getCountryIso3Code());
        } catch (Exception exception) {
            log.warn("Failed to retrieve profile id " + profileId + ": " + exception.toString());
            return false;
        }
    }
}
