package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.service.task.client.TaskServiceClient;
import com.wise.service.task.interfaces.Money;
import com.wise.service.task.interfaces.TaskAssignee;
import com.wise.service.task.interfaces.TaskStatus;
import com.wise.service.task.interfaces.command.TaskResourceCommand;
import com.wise.service.task.interfaces.command.save_task.collect_excess_money_transfer_recipient.SaveCollectExcessMoneyTransferRecipientCommand;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;

import static com.wise.service.task.interfaces.TaskResourceType.HOLD_LIMIT_EXCEEDED;

@Service
@AllArgsConstructor
@Slf4j
public class LaunchpadTaskService {

    private final LaunchpadTaskRecordService launchpadTaskRecordService;
    private final TaskServiceClient taskServiceClient;
    private final NotificationHandlerService notificationHandlerService;
    private final INotificationServiceClient notificationClient;
    private final ProfileService profileService;

    public LaunchpadTask getLaunchpadTask(Long launchpadTaskId) {
        return launchpadTaskRecordService.getLaunchpadTaskById(launchpadTaskId);
    }

    public void openLaunchpadTask(Long profileId, Long balanceReservationId, Money launchpadTaskAmount, Long transferId) {
        Profile profile = profileService.getProfileById(profileId);
        LaunchpadTask launchpadTask = getLaunchpadTaskEntry(profileId, balanceReservationId, launchpadTaskAmount);
        log.info("[openLaunchpadTask] LaunchpadTask opened: {} for profile {}", launchpadTask.getId(), profileId);
        taskServiceClient.saveTask(getNewTaskCommand(launchpadTask.getId(), launchpadTask.getCreatedAt(), profileId, launchpadTaskAmount, transferId));
        notifyCustomerToActionOnBalanceReservation(profileId, profile.getUserId(), launchpadTask.getId(), launchpadTaskAmount.getAmount(), launchpadTaskAmount.getCurrency());
    }

    public void closeLaunchpadTask(Long launchpadTaskId, LaunchpadTaskClosingReason closingReason) {
        LaunchpadTask launchpadTask = launchpadTaskRecordService.markLaunchpadTaskEntryAsClosed(launchpadTaskId, closingReason);
        log.info("[closeLaunchpadTask] LaunchpadTask closed: {} for profile {}", launchpadTaskId, launchpadTask.getProfileId());
        taskServiceClient.saveTask(getCompleteTaskCommand(launchpadTaskId, launchpadTask.getCreatedAt(), launchpadTask.getClosedAt(), launchpadTask.getProfileId()));
    }

    private LaunchpadTask getLaunchpadTaskEntry(Long profileId, Long balanceReservationId, Money launchpadTaskAmount) {
        return launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(balanceReservationId)
            .orElseGet(() -> launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId, launchpadTaskAmount));
    }

    private SaveCollectExcessMoneyTransferRecipientCommand getNewTaskCommand(Long launchpadTaskId, Instant createdAt, Long profileId, Money launchpadTaskAmount,
                                                                             Long transferId) {
        return new SaveCollectExcessMoneyTransferRecipientCommand(
            new TaskResourceCommand(
                HOLD_LIMIT_EXCEEDED,
                launchpadTaskId.toString(),
                createdAt,
                createdAt
            ),
            new TaskAssignee(
                profileId,
                null
            ),
            TaskStatus.NEW,
            null,
            launchpadTaskAmount,
            transferId
        );
    }

    private SaveCollectExcessMoneyTransferRecipientCommand getCompleteTaskCommand(Long launchpadTaskId, Instant createdAt, Instant closedAt, Long profileId) {
        return new SaveCollectExcessMoneyTransferRecipientCommand(
            new TaskResourceCommand(
                HOLD_LIMIT_EXCEEDED,
                launchpadTaskId.toString(),
                createdAt,
                closedAt
            ),
            new TaskAssignee(
                profileId,
                null
            ),
            TaskStatus.COMPLETED,
            closedAt,
            null,
            null
        );
    }

    private void notifyCustomerToActionOnBalanceReservation(Long profileId, Long userId, Long launchpadTaskId, BigDecimal reservationAmount, SiteCurrency reservationCurrency) {
        CreateMessageCommand command = notificationHandlerService.buildNotificationCommandForBalanceReservation(profileId, userId, launchpadTaskId, reservationAmount, reservationCurrency);
        log.info("[openLaunchpadTask] Sending email on balance reservation {} with id {} for profile {}", command.getNotificationId(), command.getId(), profileId);
        notificationClient.sendNotification(command);
    }
}
