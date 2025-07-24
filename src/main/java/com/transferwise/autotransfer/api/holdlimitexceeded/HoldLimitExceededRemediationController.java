package com.transferwise.autotransfer.api.holdlimitexceeded;

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient;
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.AsiaGatewayPolicy;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CompleteHoldLimitRemediation;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CompleteHoldLimitRemediationCommandValidator;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.GetHoldLimitRemediationContext;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskRecordService;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.StartHoldLimitRemediation;
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.*;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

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
    private ITasksService tasksService;
    @Autowired
    private ITaskDataSerializer taskDataSerializer;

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

    @PostMapping(path = "/manual/transfer-from-balance-reservation")
    @SecurityPolicy(anyOf = {
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    public ResponseEntity<String> manualTransferFromBalanceReservation(@PathVariable Long profileId, @RequestParam Long recipientId, @RequestParam Long balanceReservationId) {
        try {
            String taskId = scheduleTransfer(profileId, recipientId, balanceReservationId);
            return ResponseEntity.ok(taskId);
        } catch (Exception e) {
            log.error("[HoldLimitExceededRemediationController] Error while scheduling transfer from balance reservation for profileId: {}", profileId, e);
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

    private String scheduleTransfer(Long profileId, Long recipientId, Long balanceReservationId) {
        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock());
        TransferFromBalanceReservationCommand data = new TransferFromBalanceReservationCommand(profileId, recipientId, balanceReservationId);

        UUID taskId = UUID.randomUUID();
        log.info("[HoldLimitExceededRemediationController] Scheduling TRANSFER_FROM_BALANCE_RESERVATION task {}", taskId);

        tasksService.addTask(new ITasksService
            .AddTaskRequest()
            .setTaskId(taskId)
            .setData(taskDataSerializer.serializeToJson(data))
            .setType(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            .setRunAfterTime(now));
        return taskId.toString();
    }
}
