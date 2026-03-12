package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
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
public class HoldLimitBreachService {

    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
    private final TaskServiceClient taskServiceClient;
    private final NotificationHandlerService notificationHandlerService;
    private final INotificationServiceClient notificationClient;
    private final ProfileService profileService;

    public HoldLimitBreach getHoldLimitBreach(Long holdLimitBreachId) {
        return holdLimitBreachRecordService.getHoldLimitBreachById(holdLimitBreachId);
    }

    public void openHoldLimitBreach(Long profileId, Long balanceReservationId, Money holdLimitBreachAmount, Long transferId) {
        Profile profile = profileService.getProfileById(profileId);
        HoldLimitBreach holdLimitBreachTask = getHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachAmount);
        log.info("[openHoldLimitBreachTask] holdLimitBreachTask opened: {} for profile {}", holdLimitBreachTask.getId(), profileId);
        taskServiceClient.saveTask(getNewTaskCommand(holdLimitBreachTask.getId(), holdLimitBreachTask.getCreatedAt(), profileId, holdLimitBreachAmount, transferId));
        notifyCustomerToActionOnBalanceReservation(profileId, profile.getUserId(), holdLimitBreachTask.getId(), holdLimitBreachAmount.getAmount(), holdLimitBreachAmount.getCurrency());
    }

    public void closeHoldLimitBreachTask(Long holdLimitBreachTaskId, HoldLimitBreachClosingReason closingReason) {
        HoldLimitBreach holdLimitBreachTask = holdLimitBreachRecordService.markHoldLimitBreachAsClosed(holdLimitBreachTaskId, closingReason);
        log.info("[closeHoldLimitBreachTask] holdLimitBreachTask closed: {} for profile {}", holdLimitBreachTaskId, holdLimitBreachTask.getProfileId());
        taskServiceClient.saveTask(getCompleteTaskCommand(holdLimitBreachTaskId, holdLimitBreachTask.getCreatedAt(), holdLimitBreachTask.getClosedAt(), holdLimitBreachTask.getProfileId()));
    }

    private HoldLimitBreach getHoldLimitBreachEntry(Long profileId, Long balanceReservationId, Money holdLimitBreachTaskAmount) {
        return holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(balanceReservationId)
            .orElseGet(() -> holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachTaskAmount));
    }

    private SaveCollectExcessMoneyTransferRecipientCommand getNewTaskCommand(Long holdLimitBreachId, Instant createdAt, Long profileId, Money holdLimitBreachAmount,
                                                                             Long transferId) {
        return new SaveCollectExcessMoneyTransferRecipientCommand(
            new TaskResourceCommand(
                HOLD_LIMIT_EXCEEDED,
                holdLimitBreachId.toString(),
                createdAt,
                createdAt
            ),
            new TaskAssignee(
                profileId,
                null
            ),
            TaskStatus.NEW,
            null,
            holdLimitBreachAmount,
            transferId
        );
    }

    private SaveCollectExcessMoneyTransferRecipientCommand getCompleteTaskCommand(Long holdLimitBreachId, Instant createdAt, Instant closedAt, Long profileId) {
        return new SaveCollectExcessMoneyTransferRecipientCommand(
            new TaskResourceCommand(
                HOLD_LIMIT_EXCEEDED,
                holdLimitBreachId.toString(),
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

    private void notifyCustomerToActionOnBalanceReservation(Long profileId, Long userId, Long holdLimitBreachId, BigDecimal reservationAmount, SiteCurrency reservationCurrency) {
        CreateMessageCommand command = notificationHandlerService.buildNotificationCommandForBalanceReservation(profileId, userId, holdLimitBreachId, reservationAmount, reservationCurrency);
        log.info("[openHoldLimitBreach] Sending email on balance reservation {} with id {} for profile {}", command.getNotificationId(), command.getId(), profileId);
        notificationClient.sendNotification(command);
    }
}
