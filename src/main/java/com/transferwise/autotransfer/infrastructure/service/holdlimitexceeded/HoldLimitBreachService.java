package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.api.holdlimitexceeded.HoldLimitBreachTransformCommand;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreach;
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachTransformer;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.config.notification.holdlimitexceeded.ActionRequiredToReleaseReservation;
import com.transferwise.autotransfer.config.notification.holdlimitexceeded.HoldLimitExceededBalanceReservationNotificationTemplate;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitBreachUpdateEvent;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
import com.transferwise.autotransfer.util.Feature;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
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

    public void openHoldLimitBreach(Long profileId, Long balanceReservationId, Money holdLimitBreachAmount, Long transferId,
                                    MoneyValue limitAmount, MoneyValue excessAmount, String creatorClientId) {
        boolean isWPHoldLimitRemediationEnabled = isWPHoldLimitRemediationEnabled(profileId);
        HoldLimitBreach holdLimitBreachTask = getHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachAmount);
        log.info("[openHoldLimitBreachTask] holdLimitBreachTask opened: {} for profile {}", holdLimitBreachTask.getId(), profileId);
        if (isWPHoldLimitRemediationEnabled && ExcessMoneyUtil.isPartner(creatorClientId)) {
            sendHoldLimitBreachUpdateEvent(holdLimitBreachTask, creatorClientId);
        } else {
            Profile profile = profileService.getProfileById(profileId);
            taskServiceClient.saveTask(getNewTaskCommand(holdLimitBreachTask.getId(), holdLimitBreachTask.getCreatedAt(), profileId, holdLimitBreachAmount, transferId));
            String countryIso3Code = profile.getAddress() != null ? profile.getAddress().getCountryIso3Code() : null;
            var notificationId = Country.SG.countryISO3code().equalsIgnoreCase(countryIso3Code)
                ? ActionRequiredToReleaseReservation.SG_NOTIFICATION_ID : ActionRequiredToReleaseReservation.MY_NOTIFICATION_ID;

            // Backward compatibility: handle null limitAmount/excessAmount for old tasks
            AmountInformationPayload excessAmountPayload = excessAmount != null
                ? AmountInformationPayload.builder().amount(excessAmount.getValue()).currency(excessAmount.getCurrency().name()).build()
                : null;
            AmountInformationPayload limitAmountPayload = limitAmount != null
                ? AmountInformationPayload.builder().amount(limitAmount.getValue()).currency(limitAmount.getCurrency().name()).build()
                : null;

            var payload = HoldLimitExceededBalanceReservationNotificationTemplate.HoldLimitExceededNotificationPayload.builder()
                .profileId(profileId)
                .userId(profile.getUserId())
                .launchpadTaskId(holdLimitBreachTask.getId())
                .transferId(transferId)
                .reservationAmount(holdLimitBreachAmount.getAmount())
                .reservationCurrency(holdLimitBreachAmount.getCurrency())
                .excessAmount(excessAmountPayload)
                .limitAmount(limitAmountPayload)
                .notificationId(notificationId).build();
            notifyCustomerToActionOnBalanceReservation(payload);
        }
    }

    public void closeHoldLimitBreachTask(Long holdLimitBreachTaskId, HoldLimitBreachClosingReason closingReason) {
        HoldLimitBreach holdLimitBreachTask = holdLimitBreachRecordService.markHoldLimitBreachAsClosed(holdLimitBreachTaskId, closingReason);
        log.info("[closeHoldLimitBreachTask] holdLimitBreachTask closed: {} for profile {}", holdLimitBreachTaskId, holdLimitBreachTask.getProfileId());
        Long profileId = holdLimitBreachTask.getProfileId();
        Profile profile = profileService.getProfileById(profileId);
        String creatorClientId = profile.getCreatorClientId();
        if (isWPHoldLimitRemediationEnabled(profileId) && ExcessMoneyUtil.isPartner(creatorClientId)) {
            sendHoldLimitBreachUpdateEvent(holdLimitBreachTask, creatorClientId);
        } else {
            taskServiceClient.saveTask(getCompleteTaskCommand(holdLimitBreachTaskId, holdLimitBreachTask.getCreatedAt(), holdLimitBreachTask.getClosedAt(), profileId));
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
            transferId,
            null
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

    private void sendHoldLimitBreachUpdateEvent(HoldLimitBreach holdLimitBreach, String creatorClientId) {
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
        log.info("[HoldLimitBreachService] Sending HoldLimitBreachUpdate event for holdLimitBreachId {} for profile {} and clientId {}", holdLimitBreach.getId(), holdLimitBreach.getProfileId(), creatorClientId);
        kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_HOLD_LIMIT_BREACH_UPDATE, event, holdLimitBreach.getProfileId().toString());
    }

    private void notifyCustomerToActionOnBalanceReservation(HoldLimitExceededBalanceReservationNotificationTemplate.HoldLimitExceededNotificationPayload payload) {
        CreateMessageCommand command = notificationHandlerService.buildNotificationCommandForBalanceReservation(payload);
        log.info("[openHoldLimitBreach] Sending email on balance reservation {} with id {} for profile {}", command.getNotificationId(), command.getId(), payload.getProfileId());
        notificationClient.sendNotification(command);
    }
}
