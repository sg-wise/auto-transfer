package com.transferwise.autotransfer.tasks.processor;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.config.GetMoneyHeld;
import com.transferwise.autotransfer.config.NearHoldLimit;
import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.config.notification.warning.NearHoldLimitNotificationTemplate;
import com.transferwise.autotransfer.infrastructure.service.NotificationLogService;
import com.transferwise.autotransfer.model.MoneyHeldLimit;
import com.transferwise.autotransfer.model.NearHoldLimitCommand;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.NotificationLog;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class NearHoldLimitTaskProcessor implements ISyncTaskProcessor {

    private static final String NEAR_HOLD_LIMIT_NOTIFICATION_ENABLED = "NEAR_HOLD_LIMIT_NOTIFICATION_ENABLED";
    private final NearHoldLimit nearHoldLimit;
    private final GetMoneyHeld getMoneyHeld;
    private final INotificationServiceClient notificationClient;
    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final NotificationLogService notificationLogService;
    private final Features features;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            log.info("Processing NearHoldLimitCommand");
            NearHoldLimitCommand nearHoldLimitCommand = jsonConverter.toObject(task.getData(), NearHoldLimitCommand.class);

            Long profileId = nearHoldLimitCommand.profileId();
            Profile profile = profileClient.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            Optional<ExcessMoneyRefundRule> maybeNearLimitRefundRule = nearHoldLimit.getApplicableNearLimitRefundRule(profile);
            if (maybeNearLimitRefundRule.isEmpty()) {
                log.info("No near hold limit refund rule found for profile {}", profileId);
                return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
            }
            Optional<MoneyHeldLimit> maybeMoneyHeldLimit = getMoneyHeld.getMoneyHeld(profile, true);
            if (maybeMoneyHeldLimit.isEmpty() || !nearHoldLimit.isProfileNearHoldLimit(maybeMoneyHeldLimit, maybeNearLimitRefundRule)) {
                log.info("Profile {} has no money hold limit or is not near the limit", nearHoldLimitCommand.profileId());
                return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
            }

            Optional<NearHoldLimitNotificationTemplate> maybeNotificationTemplate = maybeNearLimitRefundRule
                .map(ExcessMoneyRefundRule::getNearHoldLimitNotificationConfig)
                .map(ExcessMoneyRefundRule.NearHoldLimitNotificationConfig::getNearHoldLimitNotificationTemplate);
            sendNotification(profile, maybeNotificationTemplate, maybeMoneyHeldLimit.get());
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception e) {
            log.error("Error processing NearHoldLimitCommand", e);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }

    private void sendNotification(Profile profile, Optional<NearHoldLimitNotificationTemplate> maybeNotificationTemplate, MoneyHeldLimit moneyHeldLimit) {
        if (maybeNotificationTemplate.isEmpty()) {
            log.info("No notification template found for profile {} and money held limit currency {}",
                profile.getId(), moneyHeldLimit.limitAmount().getCurrency());
            return;
        }

        CreateMessageCommand nearLimitNotificationCommand = buildNotificationCommandForNearHoldLimit(maybeNotificationTemplate.get(), profile, moneyHeldLimit);
        boolean wasNotifiedLessThanAMonthAgo = wasNotifiedLessThanAMonthAgo(profile.getId(), nearLimitNotificationCommand.getNotificationId());
        boolean featureEnabled = features.assignForProfile(NEAR_HOLD_LIMIT_NOTIFICATION_ENABLED, profile.getId());
        if (!wasNotifiedLessThanAMonthAgo && featureEnabled) {
            notificationClient.sendNotification(nearLimitNotificationCommand);
            notificationLogService.log(profile, nearLimitNotificationCommand.getNotificationId());
        }
    }

    private boolean wasNotifiedLessThanAMonthAgo(Long profileId, String notificationId) {
        Optional<NotificationLog> notificationLog = notificationLogService.getLatestLog(profileId, notificationId);

        boolean wasNotifiedLessThanAMonthAgo = notificationLog.map(NotificationLog::getNotifiedAt)
            .map(it -> it.isAfter(LocalDateTime.now().minusMonths(1)))
            .orElse(false);
        if (wasNotifiedLessThanAMonthAgo) {
            log.info("Near hold limit notification {} already sent for profile {} on {}",
                notificationId, profileId, notificationLog.get().getNotifiedAt());
        }
        return wasNotifiedLessThanAMonthAgo;
    }

    private CreateMessageCommand buildNotificationCommandForNearHoldLimit(NearHoldLimitNotificationTemplate notificationTemplate, Profile profile, MoneyHeldLimit moneyHeldLimit) {
        BigDecimal limitAmount = moneyHeldLimit.limitAmount().getValue();
        String limitCurrency = moneyHeldLimit.limitAmount().getCurrency().toString();
        BigDecimal heldAmount = moneyHeldLimit.moneyHeldInCash()
            .map(MoneyValue::getValue)
            .orElse(null);
        String heldCurrency = moneyHeldLimit.limitAmount().getCurrency().toString();
        log.info(
            "Sending near hold limit notification sent for profile {} " +
                "when held amount was {} {}, the hold limit is {} {}",
            profile.getId(), heldAmount, heldCurrency, limitAmount, limitCurrency);
        Notification notification = notificationTemplate.fillWith(moneyHeldLimit.limitAmount());
        return CreateMessageCommand.builder()
            .notificationId(notification.notificationId())
            .userId(profile.getUserId())
            .profileId(profile.getId())
            .id(UUID.randomUUID().toString())
            .payload(notification.payload())
            .build();
    }
}
