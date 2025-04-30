package com.transferwise.autotransfer.cron

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired

import java.time.Instant
import java.time.temporal.ChronoUnit

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.*

class JpyLimitExceedReminderNotificationCronJobIntTest extends BaseIntegrationSpec {
    @Autowired
    JpyLimitExceedReminderNotificationCronJob jpyLimitExceedReminderNotificationCronJob
    @Autowired
    JpyDefaultHoldingLimitTrackingActivityRepository repository
    @Autowired
    INotificationServiceClient notificationServiceClient

    def "Activity processed correctly for >= 2 months old not stopped activity - with non default limit"() {
        given:
            def activity = jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity
                    .builder()
                    .userProfileId(1L)
                    .startedAt(Instant.now().minus(63, ChronoUnit.DAYS))
                    .build()
            )

            doReturn(Instant.parse("2025-01-01T10:00:00Z")).when(mmRuleExecutorClient).getProfileLimitExpiryTime(activity.getUserProfileId(), LimitKey.HOLD_JPY_LIMITS.name())

            ArgumentCaptor<CreateMessageCommand> captor = ArgumentCaptor.forClass(CreateMessageCommand)
        when:
            jpyLimitExceedReminderNotificationCronJob.process(null)
        then:
            repository.findById(activity.getId()).get().notificationSentAt != null
            verify(notificationServiceClient, times(1)).sendNotification(captor.capture())

            captor.getValue().profileId == 1L
            captor.getValue().notificationId == "jpy-limit-2-months"
        when: "when cron job runs again, same activity is not processed and notification is not sent again"
            reset(notificationServiceClient)
            jpyLimitExceedReminderNotificationCronJob.process(null)
        then:
            verify(notificationServiceClient, times(0)).sendNotification(any())
    }

    def "Activity processed correctly for >= 2 months old not stopped activity - limit back to default"() {
        given:
            def activity = jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity
                    .builder()
                    .userProfileId(1L)
                    .startedAt(Instant.now().minus(63, ChronoUnit.DAYS))
                    .build()
            )

            doReturn(null).when(mmRuleExecutorClient).getProfileLimitExpiryTime(activity.getUserProfileId(), LimitKey.HOLD_JPY_LIMITS.name())

            ArgumentCaptor<CreateMessageCommand> captor = ArgumentCaptor.forClass(CreateMessageCommand)
        when:
            jpyLimitExceedReminderNotificationCronJob.process(null)
            activity = repository.findById(activity.getId()).get()
        then:

            activity.stoppedAt != null
            activity.stopReason == "LIMIT_RESET_DEFAULT"
            verify(notificationServiceClient, times(0)).sendNotification(captor.capture())
    }

    def "Activity not processed for < 2 months old not stopped activity"() {
        given:
            def activity = jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity
                    .builder()
                    .userProfileId(1L)
                    .startedAt(Instant.now().minus(58, ChronoUnit.DAYS))
                    .build()
            )
        when:
            jpyLimitExceedReminderNotificationCronJob.process(null)
        then:
            repository.findById(activity.getId()).get().notificationSentAt == null
            verify(notificationServiceClient, times(0)).sendNotification(any())
    }

}
