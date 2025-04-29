package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService;
import com.transferwise.autotransfer.model.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;


@Component
@Slf4j
@AllArgsConstructor
public class CompleteHoldLimitRemediation {

    private final LaunchpadTaskService launchpadTaskService;

    public void execute(CompleteHoldLimitRemediationCommand command) {

        LaunchpadTask launchpadTask = launchpadTaskService.getLaunchpadTask(command.launchpadTaskId());
        if (launchpadTask.getBalanceReservationId() != null) {
            createTransferFromBalanceReservation(launchpadTask);
        }
        launchpadTaskService.closeLaunchpadTask(command.launchpadTaskId());
    }

    private void createTransferFromBalanceReservation(LaunchpadTask launchpadTask) {
    }

}
