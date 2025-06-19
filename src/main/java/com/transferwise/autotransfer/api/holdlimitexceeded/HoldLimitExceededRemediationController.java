package com.transferwise.autotransfer.api.holdlimitexceeded;

import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.AsiaGatewayPolicy;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CompleteHoldLimitRemediationCommandValidator;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CompleteHoldLimitRemediationOrchestrator;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.GetHoldLimitRemediationContext;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskRecordService;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.StartHoldLimitRemediation;
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommandDto;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationContextResponse;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(path = {"/v1/profiles/{profileId}/hold-limit-remediation"})
@Slf4j
public class HoldLimitExceededRemediationController {

    @Autowired
    private StartHoldLimitRemediation startHoldLimitRemediation;
    @Autowired
    private CompleteHoldLimitRemediationOrchestrator completeHoldLimitRemediationOrchestrator;
    @Autowired
    private LaunchpadTaskRecordService launchpadTaskRecordService;
    @Autowired
    private GetHoldLimitRemediationContext getHoldLimitRemediationContext;
    @Autowired
    private CompleteHoldLimitRemediationCommandValidator commandValidator;

    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    @PostMapping(path = "/start", consumes = "application/json")
    public void startRemediation(@RequestBody StartHoldLimitRemediationCommand taskCommand, @PathVariable Long profileId) {
        try {
            startHoldLimitRemediation.execute(taskCommand);
        } catch (Exception e) {
            log.error("[HoldLimitExceededRemediationController] Error while opening launchpad task for profileId: {}, amount: {}, currency: {}, transferId: {}",
                profileId,
                taskCommand.launchpadTaskAmountValue(),
                taskCommand.launchpadTaskAmountCurrency(),
                taskCommand.transferId(), e);
            throw e;
        }
    }

    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class),
        @AllOf(AsiaGatewayPolicy.class)
    })
    @PostMapping(path = {"/complete"}, consumes = "application/json")
    public void completeRemediation(@RequestBody CompleteHoldLimitRemediationCommandDto commandDto, @PathVariable Long profileId) {
        try {
            commandValidator.execute(commandDto);
            completeHoldLimitRemediationOrchestrator.execute(commandDto.holdLimitRemediationMethod(), profileId, commandDto.recipientId(), commandDto.launchpadTaskId());
        } catch (Exception e) {
            log.error("[HoldLimitExceededRemediationController] Error while closing launchpad tasks for profile {}",
                profileId, e);
            throw e;
        }
    }

    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    @GetMapping(path = "/openedTasks")
    public ResponseEntity<List<LaunchpadTask>> getOpenLaunchpadTasksForProfile(@PathVariable Long profileId) {
        try {
            List<LaunchpadTask> response = launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("[HoldLimitExceededRemediationController] Error while fetching open launchpad tasks for profileId: {}", profileId, e);
            throw e;
        }
    }

    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class),
        @AllOf(AsiaGatewayPolicy.class)
    })
    @GetMapping(path = "/context/tasks/{launchpadTaskId}")
    public ResponseEntity<HoldLimitRemediationContextResponse> getContextForLaunchpadTaskId(@PathVariable Long profileId, @PathVariable Long launchpadTaskId) {
        LaunchpadTask task = launchpadTaskRecordService.getLaunchpadTaskById(launchpadTaskId);

        if (task == null) {
            return ResponseEntity.noContent().build();
        } else if (!task.getProfileId().equals(profileId)) {
            return ResponseEntity.status(403).build();
        }

        return ResponseEntity.ok(getHoldLimitRemediationContext.get(task, profileId));
    }
}
