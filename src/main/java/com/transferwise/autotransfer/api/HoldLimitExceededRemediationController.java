package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.config.security.policy.backoffice.HoldLimitExceededRemediationPolicy;
import com.transferwise.autotransfer.infrastructure.pipeline.CompleteHoldLimitRemediation;
import com.transferwise.autotransfer.infrastructure.pipeline.StartHoldLimitRemediation;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskRecordService;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import com.wise.common.security.annotations.SecurityPolicy;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"hold-limit-exceeded"})
@Slf4j
public class HoldLimitExceededRemediationController {

    @Autowired
    private StartHoldLimitRemediation startHoldLimitRemediation;

    @Autowired
    private CompleteHoldLimitRemediation completeHoldLimitRemediation;

    @Autowired
    private LaunchpadTaskRecordService launchpadTaskRecordService;

    @SecurityPolicy(HoldLimitExceededRemediationPolicy.class)
    @PostMapping(path = "/v1/manual/remediation/start", consumes = "application/json")
    public void startRemediation(@RequestBody StartHoldLimitRemediationCommand taskCommand) {
        try {
            startHoldLimitRemediation.execute(taskCommand);
        } catch (Exception e) {
            log.error("[LaunchpadTaskController] Error while opening launchpad task for profileId: {}, amount: {}, currency: {}, transferId: {}",
                taskCommand.profileId(),
                taskCommand.launchpadTaskAmountValue(),
                taskCommand.launchpadTaskAmountCurrency(),
                taskCommand.transferId(), e);
            throw e;
        }
    }

    @SecurityPolicy(HoldLimitExceededRemediationPolicy.class)
    @PostMapping(path = "/v1/manual/remediation/complete", consumes = "application/json")
    public void completeRemediation(@RequestBody CompleteHoldLimitRemediationCommand taskCommand) {
        try {
            completeHoldLimitRemediation.execute(taskCommand);
        } catch (Exception e) {
            log.error("[LaunchpadTaskController] Error while closing launchpad task {}",
                taskCommand.launchpadTaskId(), e);
            throw e;
        }
    }

    @SecurityPolicy(HoldLimitExceededRemediationPolicy.class)
    @GetMapping(path = "/v1/profile/{profileId}/getOpenLaunchpadTasks")
    public ResponseEntity<List<LaunchpadTask>> getOpenLaunchpadTasksForProfile(@PathVariable Long profileId) {
        try {
            List<LaunchpadTask> response = launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("[LaunchpadTaskController] Error while fetching open launchpad tasks for profileId: {}", profileId, e);
            throw e;
        }
    }
}
