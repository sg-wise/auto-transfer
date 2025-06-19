package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod;
import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT;
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT;
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod.REFUND_TO_SENDER;

@Component
@Slf4j
@AllArgsConstructor
public class CompleteHoldLimitRemediationOrchestrator {

    private final CompleteHoldLimitRemediation completeHoldLimitRemediation;
    private final LaunchpadTaskRecordService launchpadTaskRecordService;

    public void execute(HoldLimitRemediationMethod method, Long profileId, Long recipientId, Long launchpadTaskId) {
        if (EXCESS_MONEY_ACCOUNT.equals(method)) {
            // Ideally, this is the location where we should call asia-gateway to set up the excess money account but this causes a recursive call
            // between postExcessMoneyAccount && completeHoldLimitRemediation. I'm intentionally backlogging this for now for implementation speed
            closeAllOpenTasksForProfile(profileId, recipientId);
        } else if (ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT.equals(method)) {
            if (launchpadTaskId == null)
                throw new IllegalStateException("LaunchpadTaskId is null, cannot determine which launchpad task to close for profile: " + profileId);
            completeHoldLimitRemediation.execute(new CompleteHoldLimitRemediationCommand(launchpadTaskId, recipientId));
        } else if (REFUND_TO_SENDER.equals(method)) {
            throw new UnsupportedOperationException("Unsupported method: " + method);
            // We want to unreserve
            // We want to trigger BDP's create payment return
            // We want to close tassks here
        }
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
