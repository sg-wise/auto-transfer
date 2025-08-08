package com.transferwise.autotransfer.api.holdlimitexceeded;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.AsiaGatewayPolicy;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.*;
import com.transferwise.autotransfer.model.holdlimitexceeded.*;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.crossstore.ChangeSetPersister;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = {"/v1/profiles/{profileId}/hold-limit-remediation"})
@Slf4j
public class HoldLimitExceededRemediationController {

    @Autowired
    private StartHoldLimitRemediation startHoldLimitRemediation;
    @Autowired
    private CompleteHoldLimitRemediation completeHoldLimitRemediation;
    @Autowired
    private LaunchpadTaskRecordService launchpadTaskRecordService;
    @Autowired
    private GetHoldLimitRemediationContext getHoldLimitRemediationContext;
    @Autowired
    private CompleteHoldLimitRemediationCommandValidator commandValidator;
    @Autowired
    private AsiaGatewayClient asiaGatewayClient;
    @Autowired
    private NotificationHandlerService notificationHandlerService;
    @Autowired
    private INotificationServiceClient notificationServiceClient;
    @Autowired
    private ManualHoldLimitRemediationComplete manualHoldLimitRemediationComplete;
    @Autowired
    private LaunchpadTaskService launchpadTaskService;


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
    public ResponseEntity<HttpStatus> completeRemediation(@RequestBody CompleteHoldLimitRemediationCommandDto commandDto, @PathVariable Long profileId) {
        try {
            boolean isCommandValid = commandValidator.validate(commandDto);

            if (!isCommandValid) {
                log.error("[HoldLimitExceededRemediationController] Invalid command for profileId: {}, commandDto: {}", profileId, commandDto);
                return ResponseEntity.badRequest().build();
            }

            CompleteHoldLimitRemediationCommand command = new CompleteHoldLimitRemediationCommand(
                commandDto.holdLimitRemediationMethod(),
                commandDto.launchpadTaskId(),
                commandDto.recipientId(),
                commandDto.depositPaymentId(),
                profileId
            );
            completeHoldLimitRemediation.execute(command);

            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("[HoldLimitExceededRemediationController] Error while closing launchpad tasks for profile {}",
                profileId, e);
            return ResponseEntity.internalServerError().build();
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

    @PostMapping(path = "/manual/complete")
    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity<HttpStatus> manualHoldLimitRemediationComplete(@RequestBody ManualHoldLimitRemediationCommand command) {
        try {
            manualHoldLimitRemediationComplete.execute(command);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("[HoldLimitExceededRemediationController] Error while scheduling manualHoldLimitRemediationComplete for profile: {} with recipient: {}, for balanceReservationId: {}", command.profileId(), command.recipientId(), command.balanceReservationId(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping(path = "/invalid-external-account/delete")
    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity<HttpStatus> deleteInvalidExternalAccount(@PathVariable Long profileId, @RequestBody InvalidExternalAccountDto invalidExternalAccountDto) {
        log.info("[DebugController.deleteInvalidExternalAccount] Fetch external account for profileId: {}", profileId);
        ExcessMoneyAccountModel externalAccount = asiaGatewayClient.getExcessMoneyAccount(profileId);
        if (externalAccount == null) {
            return ResponseEntity.notFound().build();
        }
        log.info("[DebugController.deleteInvalidExternalAccount] Deleting invalid external account for profileId: {}", profileId);
        asiaGatewayClient.deleteExcessMoneyAccount(profileId);
        log.info("[DebugController.deleteInvalidExternalAccount] Notifying customer of deletions for profileId: {}", profileId);
        notificationServiceClient.sendNotification(notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(profileId, invalidExternalAccountDto.userId(), invalidExternalAccountDto.currency()));
        return ResponseEntity.ok().build();
    }

    // Only use when you are sure that the task is not needed anymore and the funds for the customer have been returned.
    @PostMapping(path = "/launchpadTask/{launchpadTaskId}/close")
    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity<String> closeLaunchpadTask(@PathVariable Long profileId, @PathVariable Long launchpadTaskId) {
        try {
            LaunchpadTask launchpadTask = launchpadTaskRecordService.getLaunchpadTaskById(launchpadTaskId);
            if (launchpadTask == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Invalid request for launchpadTask " + launchpadTaskId);
            }
            if (!launchpadTask.getProfileId().equals(profileId)) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("launchpadTask " + launchpadTaskId + " does not belong to profile " + profileId);
            }
            if( launchpadTask.getClosedAt() != null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("launchpadTask " + launchpadTaskId + " is already closed");
            }
            launchpadTaskService.closeLaunchpadTask(launchpadTaskId, LaunchpadTaskClosingReason.MANUALLY_CLOSED);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("[HoldLimitExceededRemediationController] Error while closing launchpad task {} for profile: {} ", launchpadTaskId, profileId, e);
            return ResponseEntity.internalServerError().build();
        }
    }

}
