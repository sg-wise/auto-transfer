package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.infrastructure.pipeline.holdlimitexceeded.CompleteHoldLimitRemediation;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskRecordService;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import java.util.List;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@AllArgsConstructor
public class CompleteHoldLimitRemediationOrchestrator {

    private final CompleteHoldLimitRemediation completeHoldLimitRemediation;
    private final AsiaGatewayClient asiaGatewayClient;
    private final LaunchpadTaskRecordService launchpadTaskRecordService;

    public void execute(Long profileId, Long recipientId, Long launchpadTaskId) {

        if (isExternalAccountForProfile(profileId, recipientId)) {
            // complete all open launchpad tasks for profile if the recipient is External Account
            closeAllOpenTasksForProfile(profileId, recipientId);
        } else {
            if (launchpadTaskId == null) {
                throw new IllegalStateException("LaunchpadTaskId is null, cannot determine which launchpad task to close for profile: " + profileId);
            }
            // complete only specific launchpad task if the recipient is not External Account
            completeHoldLimitRemediation.execute(new CompleteHoldLimitRemediationCommand(launchpadTaskId, recipientId));
        }
    }

    private boolean isExternalAccountForProfile(Long profileId, Long recipientId) {
        ExcessMoneyAccountModel excessMoneyAccount = asiaGatewayClient.getExcessMoneyAccount(profileId);
        if (excessMoneyAccount == null) {
            log.warn("[CompleteHoldLimitRemediationOrchestrator] No excess money account found for profileId: {}", profileId);
            return false;
        }
        if (!excessMoneyAccount.getRecipientId().equals(recipientId)) {
            log.warn("[CompleteHoldLimitRemediationOrchestrator] External Account recipient: {}.Given recipient Id {} is not the external account for the profile: {}", excessMoneyAccount.getRecipientId(), recipientId, profileId);
            return false;
        }
        return true;
    }

    private void closeAllOpenTasksForProfile(Long profileId, Long recipientId) {
        List<LaunchpadTask> openLaunchpadTasksForProfile = launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId);
        log.info("[CompleteHoldLimitRemediationOrchestrator] Given recipient: {} is External Account for profileId: {}, closing {} tasks for profile.",
            recipientId, profileId,
            openLaunchpadTasksForProfile.stream().map(LaunchpadTask::getId).collect(Collectors.toList()));
        for (LaunchpadTask launchpadTask : openLaunchpadTasksForProfile) {
            completeHoldLimitRemediation.execute(new CompleteHoldLimitRemediationCommand(launchpadTask.getId(), recipientId));
        }
    }

}
