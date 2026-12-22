package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.infrastructure.service.MCADeactivationLogService;
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivateMca {

    private final MCADeactivationLogService mcaDeactivationLogService;
    private final MCADeactivationService mcaDeactivationService;

    public void execute(Long profileId) {
        if (!mcaDeactivationLogService.latestLogIsDeactivate(profileId)) {
            log.info("[ActivateMca] Latest log is not deactivated for profile {}", profileId);
            return;
        }

        mcaDeactivationService.activateMcaWithSafeDepositAccountActivation(profileId);
        mcaDeactivationLogService.log(profileId, ACTIVATE);
    }
}
