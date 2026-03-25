package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.api.holdlimitexceeded.HoldLimitBreachTransformCommand;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreach;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachTransformer;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitBreachUpdateEvent;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.util.Feature;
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
    private final Features features;
    private final IKafkaHelper kafkaHelper;
    private final PublicHoldLimitBreachTransformer publicHoldLimitBreachTransformer;

    public HoldLimitBreach getHoldLimitBreach(Long holdLimitBreachId) {
        return holdLimitBreachRecordService.getHoldLimitBreachById(holdLimitBreachId);
    }

    public void openHoldLimitBreach(Long profileId, Long balanceReservationId, Money holdLimitBreachAmount, Long transferId) {
        boolean isWPHoldLimitRemediationEnabled = isWPHoldLimitRemediationEnabled(profileId);
        HoldLimitBreach holdLimitBreachTask = getHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachAmount);
        log.info("[openHoldLimitBreachTask] holdLimitBreachTask opened: {} for profile {}", holdLimitBreachTask.getId(), profileId);
        if (isWPHoldLimitRemediationEnabled) {
            sendHoldLimitBreachUpdateEvent(holdLimitBreachTask);
        } else {
            Profile profile = profileService.getProfileById(profileId);
            taskServiceClient.saveTask(getNewTaskCommand(holdLimitBreachTask.getId(), holdLimitBreachTask.getCreatedAt(), profileId, holdLimitBreachAmount, transferId));
            notifyCustomerToActionOnBalanceReservation(profileId, profile.getUserId(), holdLimitBreachTask.getId(), holdLimitBreachAmount.getAmount(), holdLimitBreachAmount.getCurrency());
        }
    }

    public void closeHoldLimitBreachTask(Long holdLimitBreachTaskId, HoldLimitBreachClosingReason closingReason) {
        HoldLimitBreach holdLimitBreachTask = holdLimitBreachRecordService.markHoldLimitBreachAsClosed(holdLimitBreachTaskId, closingReason);
        log.info("[closeHoldLimitBreachTask] holdLimitBreachTask closed: {} for profile {}", holdLimitBreachTaskId, holdLimitBreachTask.getProfileId());
        if (isWPHoldLimitRemediationEnabled(holdLimitBreachTask.getProfileId())) {
            sendHoldLimitBreachUpdateEvent(holdLimitBreachTask);
        } else {
            taskServiceClient.saveTask(getCompleteTaskCommand(holdLimitBreachTaskId, holdLimitBreachTask.getCreatedAt(), holdLimitBreachTask.getClosedAt(), holdLimitBreachTask.getProfileId()));
        }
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

    private boolean isWPHoldLimitRemediationEnabled(Long profileId) {
        boolean isEnabled = features.assignForProfile(Feature.WP_HOLD_LIMIT_REMEDIATION_ENABLED, profileId);
        if (isEnabled) {
            log.info("[HoldLimitBreachService] Feature {} is enabled for profile {}", Feature.WP_HOLD_LIMIT_REMEDIATION_ENABLED, profileId);
        }
        return isEnabled;
    }

    private void sendHoldLimitBreachUpdateEvent(HoldLimitBreach holdLimitBreach) {
        PublicHoldLimitBreach publicHoldLimitBreach = publicHoldLimitBreachTransformer.toPresentation(new HoldLimitBreachTransformCommand(holdLimitBreach));
        HoldLimitBreachUpdateEvent event = HoldLimitBreachUpdateEvent.builder()
            .id(publicHoldLimitBreach.id())
            .profileId(publicHoldLimitBreach.profileId())
            .amount(publicHoldLimitBreach.amount())
            .currency(publicHoldLimitBreach.currency())
            .createdAt(publicHoldLimitBreach.createdAt())
            .updatedAt(publicHoldLimitBreach.updatedAt())
            .closingReason(publicHoldLimitBreach.closingReason())
            .state(publicHoldLimitBreach.state())
            .build();
        log.info("[HoldLimitBreachService] Sending HoldLimitBreachUpdate event for holdLimitBreachId {} for profile {}", holdLimitBreach.getId(), holdLimitBreach.getProfileId());
        kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_HOLD_LIMIT_BREACH_UPDATE, event, holdLimitBreach.getProfileId().toString());
    }

    private void notifyCustomerToActionOnBalanceReservation(Long profileId, Long userId, Long holdLimitBreachId, BigDecimal reservationAmount, SiteCurrency reservationCurrency) {
        CreateMessageCommand command = notificationHandlerService.buildNotificationCommandForBalanceReservation(profileId, userId, holdLimitBreachId, reservationAmount, reservationCurrency);
        log.info("[openHoldLimitBreach] Sending email on balance reservation {} with id {} for profile {}", command.getNotificationId(), command.getId(), profileId);
        notificationClient.sendNotification(command);
    }
}
