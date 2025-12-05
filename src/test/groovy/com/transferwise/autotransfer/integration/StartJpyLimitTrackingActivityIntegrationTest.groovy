package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.common.RateService
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.Money
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.tasks.domain.Task
import com.wise.balance.interfaces.event.v2.StepEvent
import com.wise.balance.interfaces.vo.v4.BalanceValue
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import static org.junit.jupiter.api.Assertions.assertEquals
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class StartJpyLimitTrackingActivityIntegrationTest extends BaseIntegrationSpec {
    @Autowired
    BalanceClient balanceClient

    @Autowired
    RateService rateService

    static DEFAULT_JPY_HOLDING_LIMIT = 1_000_000L

    @Unroll
    def "When there is a deposit/withdrawal event for a JP profile with excess money and limit isn't default limit, START_JPY_LIMIT_ACTIVITY_TRACKING event is fired and runs fine"(StepEvent event, String topic) {
        given:
            def profile = PersonalProfile.builder().id(event.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", event.getProfileId())

            doReturn(Money.of(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY)).when(mmRuleExecutorClient).getProfileLimit(event.getProfileId(), LimitKey.HOLD_JPY_LIMITS.name())

            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 2L), SiteCurrency.JPY))).when(balanceClient).getProfileBalances(eq(event.getProfileId()), any())
        when:
            wkpTestService.sendJsonMessage(topic, event.stepId, event)
        then:
            List<Task> tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assertEquals(1, tasks.size())
        when:
            testTaskHelper.waitForTaskToFinish(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
        then:
            List<JpyDefaultHoldingLimitTrackingActivity> trackingActivityList = jpyDefaultHoldingLimitTrackingActivityRepository.findAllByUserProfileId(event.getProfileId())
            trackingActivityList.size() == 1
            trackingActivityList.get(0).userProfileId == event.getProfileId()
            trackingActivityList.get(0).startedAt == event.getCreationTime()
            trackingActivityList.get(0).startedByStepId == event.getStepId()
            trackingActivityList.get(0).startedByTransactionId == event.getTransactionId()
        where:
            event                           | topic
            EventFactory.aDepositEvent()    | KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC
            EventFactory.aWithdrawalEvent() | KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC
    }

    def "Activity is correctly stopped when new event is received"() {
        given:
            StepEvent event = EventFactory.aDepositEvent()

            jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity.builder()
                    .userProfileId(event.getProfileId())
                    .startedAt(event.getCreationTime())
                    .startedByStepId(event.getStepId())
                    .startedByTransactionId(event.getTransactionId())
                    .build()
            )
        when:
            def profile = PersonalProfile.builder().id(event.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", event.getProfileId())

            doReturn(Money.of(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY)).when(mmRuleExecutorClient).getProfileLimit(event.getProfileId(), LimitKey.HOLD_JPY_LIMITS.name())

            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY))).when(balanceClient).getProfileBalances(eq(event.getProfileId()), any())

            StepEvent newEvent = EventFactory.aWithdrawalEvent()
            newEvent.setProfileId(event.profileId)
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, newEvent.stepId, newEvent)
        then:
            List<Task> tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assertEquals(1, tasks.size())
        when:
            testTaskHelper.waitForTaskToFinish(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            List<JpyDefaultHoldingLimitTrackingActivity> trackingActivityList = jpyDefaultHoldingLimitTrackingActivityRepository.findAllByUserProfileId(newEvent.getProfileId())
            JpyDefaultHoldingLimitTrackingActivity notStopped = trackingActivityList.stream().filter { it.stoppedAt == null }.findFirst().get()
            JpyDefaultHoldingLimitTrackingActivity stopped = trackingActivityList.stream().filter { it.stoppedAt != null }.findFirst().get()

        then:
            trackingActivityList.size() == 2
            notStopped.startedAt == newEvent.getCreationTime()
            notStopped.startedByStepId == newEvent.getStepId()
            notStopped.startedByTransactionId == newEvent.getTransactionId()

            stopped.stopReason == JpyDefaultHoldingLimitTrackingActivity.stopReason.NEW_EVENT_OCCURRED.name()
            stopped.stoppedAt == newEvent.getCreationTime()
    }

    def "Activity is NOT stopped when out of order(old) event is received"() {
        given:
            StepEvent event = EventFactory.aDepositEvent()

            jpyDefaultHoldingLimitTrackingActivityRepository.save(
                JpyDefaultHoldingLimitTrackingActivity.builder()
                    .userProfileId(event.getProfileId())
                    .startedAt(event.getCreationTime())
                    .startedByStepId(event.getStepId())
                    .startedByTransactionId(event.getTransactionId())
                    .build()
            )
        when:
            def profile = PersonalProfile.builder().id(event.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(event.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", event.getProfileId())

            doReturn(Money.of(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY)).when(mmRuleExecutorClient).getProfileLimit(event.getProfileId(), LimitKey.HOLD_JPY_LIMITS.name())

            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY))).when(balanceClient).getProfileBalances(eq(event.getProfileId()), any())

            StepEvent newEvent = EventFactory.aWithdrawalEvent()
            newEvent.setProfileId(event.profileId)

            // Key difference from previous test - We want to ignore unordered events
            newEvent.setCreationTime(event.getCreationTime().minusSeconds(1))
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, newEvent.stepId, newEvent)
        then:
            List<Task> tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assertEquals(1, tasks.size())
        when:
            testTaskHelper.waitForTaskToFinish(TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            List<JpyDefaultHoldingLimitTrackingActivity> trackingActivityList = jpyDefaultHoldingLimitTrackingActivityRepository.findAllByUserProfileId(newEvent.getProfileId())
            JpyDefaultHoldingLimitTrackingActivity notStopped = trackingActivityList.stream().filter { it.stoppedAt == null }.findFirst().get()
            Optional<JpyDefaultHoldingLimitTrackingActivity> maybeStopped = trackingActivityList.stream().filter { it.stoppedAt != null }.findFirst()

        then:
            trackingActivityList.size() == 1
            notStopped
            maybeStopped.isEmpty()

            notStopped.startedAt == event.getCreationTime()
            notStopped.startedByStepId == event.getStepId()
            notStopped.startedByTransactionId == event.getTransactionId()
    }

    def "START_JPY_LIMIT_ACTIVITY_TRACKING event isn't fired for non JP profiles"() {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            def profile = PersonalProfile.builder().id(withdrawalEvent.profileId).address(AddressFactory.aSingaporeanAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", withdrawalEvent.getProfileId())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then:
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name() }
            testTasksService.getInterceptedNewTasks().size() == 0
    }

    def "START_JPY_LIMIT_ACTIVITY_TRACKING event isn't fired when JP limits don't apply"() {
        // This case is HIGHLY unlikely but testing it just in case the logic between auto-transfer and mm-r-e diverges
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            def profile = PersonalProfile.builder().id(withdrawalEvent.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", withdrawalEvent.getProfileId())

            doReturn(null).when(mmRuleExecutorClient).getProfileLimit(withdrawalEvent.getProfileId(), LimitKey.HOLD_JPY_LIMITS.name())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then:
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name() }
            testTasksService.getInterceptedNewTasks().size() == 0
    }

    def "START_JPY_LIMIT_ACTIVITY_TRACKING event isn't fired for JP profiles with default limit"() {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            def profile = PersonalProfile.builder().id(withdrawalEvent.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", withdrawalEvent.getProfileId())

            doReturn(Money.of(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT), SiteCurrency.JPY)).when(mmRuleExecutorClient).getProfileLimit(withdrawalEvent.getProfileId(), LimitKey.HOLD_JPY_LIMITS.name())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then:
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name() }
            testTasksService.getInterceptedNewTasks().size() == 0
    }

    @Unroll
    def "START_JPY_LIMIT_ACTIVITY_TRACKING event isn't fired for JP profiles with custom limit and is holding nothing/less/invested amounts"(List<BalanceValue> balanceValueList) {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            def profile = PersonalProfile.builder().id(withdrawalEvent.profileId).address(AddressFactory.aJapaneseAddress()).build()
            doReturn(profile).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", withdrawalEvent.getProfileId())

            doReturn(Money.of(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY)).when(mmRuleExecutorClient).getProfileLimit(withdrawalEvent.getProfileId(), LimitKey.HOLD_JPY_LIMITS.name())

            doReturn(balanceValueList).when(balanceClient).getProfileBalances(eq(withdrawalEvent.getProfileId()), any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then:
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name() }
            testTasksService.getInterceptedNewTasks().size() == 0
        where:
            balanceValueList << [
                List.of(),
                List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT - 1L), SiteCurrency.JPY)),
                List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(DEFAULT_JPY_HOLDING_LIMIT + 1L), SiteCurrency.JPY, true, true, true))
            ]
    }

    def "START_JPY_LIMIT_ACTIVITY_TRACKING event isn't fired for missing profiles"() {
        given:
            def withdrawalEvent = EventFactory.aWithdrawalEvent()
            doReturn(null).when(profileClient).getProfileById(eq(withdrawalEvent.getProfileId()))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", withdrawalEvent.getProfileId())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_WITHDRAWAL_EVENT_TOPIC, withdrawalEvent.stepId, withdrawalEvent)
        then:
            testTasksService.interceptNewTasks { it -> it.getType() == TaskType.START_JPY_LIMIT_ACTIVITY_TRACKING.name() }
            testTasksService.getInterceptedNewTasks().size() == 0
    }
}
