package com.transferwise.autotransfer.cron;

import com.transferwise.autotransfer.client.mmruleexecutor.InternalMmRuleExecutorClient;
import com.transferwise.autotransfer.infrastructure.service.jpydefaultholdinglimitnotif.SendJpyDefaultHoldingLimitNotif;
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity;
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.baseutils.transactionsmanagement.ITransactionsHelper;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.transferwise.tasks.impl.jobs.interfaces.IJob;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity.stopReason.LIMIT_RESET_DEFAULT;

@Slf4j
@Component
public class JpyLimitExceedReminderNotificationCronJob implements IJob {
    private final JpyDefaultHoldingLimitTrackingActivityRepository jpyDefaultHoldingLimitTrackingActivityRepository;
    private final ITransactionsHelper transactionsHelper;
    private final InternalMmRuleExecutorClient mmRuleExecutorClient;
    private final SendJpyDefaultHoldingLimitNotif sendJpyDefaultHoldingLimitNotif;

    public JpyLimitExceedReminderNotificationCronJob(JpyDefaultHoldingLimitTrackingActivityRepository jpyDefaultHoldingLimitTrackingActivityRepository, ITransactionsHelper transactionsHelper, InternalMmRuleExecutorClient internalMmRuleExecutorClient, SendJpyDefaultHoldingLimitNotif sendJpyDefaultHoldingLimitNotif) {
        this.jpyDefaultHoldingLimitTrackingActivityRepository = jpyDefaultHoldingLimitTrackingActivityRepository;
        this.transactionsHelper = transactionsHelper;
        this.mmRuleExecutorClient = internalMmRuleExecutorClient;
        this.sendJpyDefaultHoldingLimitNotif = sendJpyDefaultHoldingLimitNotif;
    }

    @Override
    public ZonedDateTime getNextRunTime() {
        // Twice a day, 12pm and 6pm Japan Time
        return CronExpression.parse("0 0 12,18 ? * *").next(ZonedDateTime.ofInstant(ClockHolder.getClock().instant(), ZoneId.of("Asia/Tokyo")));
    }

    @Override
    public ProcessResult process(ITask task) {
        List<JpyDefaultHoldingLimitTrackingActivity> allOngoingActivity = jpyDefaultHoldingLimitTrackingActivityRepository.findAllNotStoppedAndNotificationNotSentActivityOlderThanTwoMonths();
        for (JpyDefaultHoldingLimitTrackingActivity activity : allOngoingActivity) {

            Instant profileLimitExpiryTime = mmRuleExecutorClient.getProfileLimitExpiryTime(activity.getUserProfileId(), LimitKey.HOLD_JPY_LIMITS.name());
            if (profileLimitExpiryTime == null) {
                // Ideally this should've been done when we received the LimitChangedEvent during expiry but being defensive here
                activity.setStopReason(LIMIT_RESET_DEFAULT.name());
                activity.setStoppedAt(ClockHolder.getClock().instant());
                jpyDefaultHoldingLimitTrackingActivityRepository.save(activity);
                continue;
            }

            log.info("[JpyLimitExceedReminderNotificationCronJob] Sending out notification for {}", activity.getUserProfileId());
            sendOutNotificationAndUpdateActivityRepository(activity, profileLimitExpiryTime);
        }
        return new ProcessResult().setResultCode(ProcessResult.ResultCode.SUCCESS);
    }

    @Override
    public ITaskRetryPolicy getFailureRetryPolicy() {
        return new ExponentialTaskRetryPolicy().setDelay(Duration.ofMinutes(1)).setMaxCount(3);
    }

    private void sendOutNotificationAndUpdateActivityRepository(JpyDefaultHoldingLimitTrackingActivity activity, Instant expiryTime) {
        transactionsHelper.withTransaction().asNew().call(
          () -> {
              try {
                  activity.setNotificationSentAt(ClockHolder.getClock().instant());
                  jpyDefaultHoldingLimitTrackingActivityRepository.save(activity);
                  sendJpyDefaultHoldingLimitNotif.execute(activity.getUserProfileId(), expiryTime);
              } catch (Exception e) {
                  log.error("[JpyLimitExceedReminderNotificationCronJob] Error while sending notification for {}: {}", activity.getUserProfileId(), e.getMessage());
                  // Rollback transaction
                  throw new RuntimeException("Error while sending notification", e);
              }

              return null;
          });
    }
}
