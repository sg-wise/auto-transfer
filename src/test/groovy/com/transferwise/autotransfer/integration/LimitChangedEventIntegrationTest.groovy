package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess
import com.transferwise.tasks.domain.Task
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey
import com.wise.mmruleexecutor.limits.interfaces.model.events.LimitChangedEvent
import com.wise.mmruleexecutor.limits.interfaces.model.events.LimitChangedType
import groovy.util.logging.Slf4j
import reactor.core.publisher.Mono
import spock.lang.Unroll

import static com.transferwise.autotransfer.receiveonly.tasks.HandleExpiredLimitsTaskProcessor.FEATURE_FLAG_TO_SOFT_BLOCK_CUSTOMERS_FROM_INCREASING_LIMIT
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.*

@Slf4j
class LimitChangedEventIntegrationTest extends BaseIntegrationSpec {
    @Unroll
    def "LimitChangedEvent is received, we fire off a HANDLE_LIMIT_CHANGED task, a EXCESS_MONEY_CHECK task, and a RECURRING_EXCESS_MONEY_CHECK task if needed"(Boolean hasExcessMoney) {
        given:
            reset(features)
            testTaskHelper.resetTasks()

            def profileId = 1L
            def aJPProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.JP])

            def balanceQuery = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

            def limitChangedEvent = LimitChangedEvent.builder()
                .limitKey(LimitKey.HOLD_JPY_LIMITS.name())
                .type(LimitChangedType.EXPIRED)
                .profileId(profileId)
                .eventUuid(UUID.randomUUID().toString())
                .currency(SiteCurrency.JPY)
                .build()

            doReturn(aJPProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", profileId)
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0)
            doReturn([BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1_000_001L), SiteCurrency.JPY, true, true)]).when(balanceClient).getProfileBalances(eq(profileId), eq(balanceQuery))
            doReturn(Mono.empty()).when(japanVerificationServiceClientSpy).getActiveBalanceLimitExcessForProfile(profileId)
            doReturn(Mono.just(BalanceLimitExcess.builder().id(1L).build())).when(japanVerificationServiceClientSpy).startBalanceLimitExcessForProfile(eq(profileId), any(), any())

            doReturn(hasExcessMoney).when(getExcessMoney).exists(eq(profileId))
            doReturn(true).when(features).saveAssignmentForProfile(FEATURE_FLAG_TO_SOFT_BLOCK_CUSTOMERS_FROM_INCREASING_LIMIT, profileId, true)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.LIMIT_CHANGED_EVENT, limitChangedEvent.eventUuid, limitChangedEvent)
        then:
            // This mean that the recurring excess money check task has run, failed and is waiting to be retried
            testTaskHelper.waitForTaskToRetry(TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), null, 5)
            List<Task> handleLimitChangeTasks = testTaskHelper.getTasks(TaskType.HANDLE_LIMIT_CHANGED_EVENT.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assert handleLimitChangeTasks.size() == 1
            assert handleLimitChangeTasks.getFirst().getStatus() == 'DONE'

            // We turn on the feature flag only when the profile has excess money
            verify(features, times(hasExcessMoney ? 1 : 0)).saveAssignmentForProfile(FEATURE_FLAG_TO_SOFT_BLOCK_CUSTOMERS_FROM_INCREASING_LIMIT, profileId, true) || true

            List<Task> excessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.EXCESS_MONEY_CHECK.name(), null)
            assert excessMoneyCheckTasks.size() == 1
            assert excessMoneyCheckTasks.getFirst().getStatus() == 'DONE'

            // Recurring is fired since customer is above the 1M JPY default holding limit and there's no Balance Limit Excess for the profile
            List<Task> recurringExcessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), null)
            assert recurringExcessMoneyCheckTasks.size() == 1
            assert recurringExcessMoneyCheckTasks.getFirst().getStatus() == 'WAITING'
        where:
            hasExcessMoney << [true, false]
    }

    def "Generally same as 1st case except profile already has Balance Limit Excess, hence no RECURRING_EXCESS_MONEY_CHECK is fired"() {
        given:
            testTaskHelper.resetTasks()
            def profileId = 1L
            def aJPProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.JP])

            def balanceQuery = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

            def limitChangedEvent = LimitChangedEvent.builder()
                .limitKey(LimitKey.HOLD_JPY_LIMITS.name())
                .type(LimitChangedType.EXPIRED)
                .profileId(profileId)
                .eventUuid(UUID.randomUUID().toString())
                .currency(SiteCurrency.JPY)
                .build()

            doReturn(aJPProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", profileId)
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0)
            doReturn([BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1_000_001L), SiteCurrency.JPY, true, true)]).when(balanceClient).getProfileBalances(eq(profileId), eq(balanceQuery))
            doReturn(Mono.just(BalanceLimitExcess.builder().build())).when(japanVerificationServiceClientSpy).getActiveBalanceLimitExcessForProfile(profileId)
            doReturn(Mono.just(BalanceLimitExcess.builder().id(1L).build())).when(japanVerificationServiceClientSpy).startBalanceLimitExcessForProfile(eq(profileId), any(), any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.LIMIT_CHANGED_EVENT, limitChangedEvent.eventUuid, limitChangedEvent)
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.EXCESS_MONEY_CHECK.name(), null, 5)

            List<Task> handleLimitChangeTasks = testTaskHelper.getTasks(TaskType.HANDLE_LIMIT_CHANGED_EVENT.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assert handleLimitChangeTasks.size() == 1 // 15 16
            assert handleLimitChangeTasks.getFirst().getStatus() == 'DONE'

            List<Task> excessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.EXCESS_MONEY_CHECK.name(), null)
            assert excessMoneyCheckTasks.size() == 1
            assert excessMoneyCheckTasks.getFirst().getStatus() == 'DONE'

            List<Task> recurringExcessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), null)
            assert recurringExcessMoneyCheckTasks.size() == 0
    }

    def "Generally same as 1st case except profile has no excess money, hence no RECURRING_EXCESS_MONEY_CHECK is fired"() {
        given:
            testTaskHelper.resetTasks()

            def profileId = 1L
            def aJPProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.JP])

            def balanceQuery = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

            def limitChangedEvent = LimitChangedEvent.builder()
                .limitKey(LimitKey.HOLD_JPY_LIMITS.name())
                .type(LimitChangedType.EXPIRED)
                .profileId(profileId)
                .eventUuid(UUID.randomUUID().toString())
                .currency(SiteCurrency.JPY)
                .build()

            doReturn(aJPProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(true).when(features).isEnabledForProfile("jpn_profiles_with_type1_balance_limit", profileId)
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0)
            doReturn([BalanceHelper.makeBalanceValue(BigDecimal.valueOf(999_999L), SiteCurrency.JPY, true, true)]).when(balanceClient).getProfileBalances(eq(profileId), eq(balanceQuery))
            doReturn(Mono.empty()).when(japanVerificationServiceClientSpy).getActiveBalanceLimitExcessForProfile(profileId)
            doReturn(Mono.just(BalanceLimitExcess.builder().id(1L).build())).when(japanVerificationServiceClientSpy).startBalanceLimitExcessForProfile(eq(profileId), any(), any())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.LIMIT_CHANGED_EVENT, limitChangedEvent.eventUuid, limitChangedEvent)
        then:
            // This mean that the recurring excess money check task has run, failed and is waiting to be retried
            testTaskHelper.waitForTaskToFinish(TaskType.EXCESS_MONEY_CHECK.name(), null, 5)

            List<Task> handleLimitChangeTasks = testTaskHelper.getTasks(TaskType.HANDLE_LIMIT_CHANGED_EVENT.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assert handleLimitChangeTasks.size() == 1
            assert handleLimitChangeTasks.getFirst().getStatus() == 'DONE'

            List<Task> excessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.EXCESS_MONEY_CHECK.name(), null)
            assert excessMoneyCheckTasks.size() == 1
            assert excessMoneyCheckTasks.getFirst().getStatus() == 'DONE'

            List<Task> recurringExcessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), null)
            assert recurringExcessMoneyCheckTasks.size() == 0
    }

    def "LimitChangedEvent is received but not for HOLD_JPY_LIMITS, we first fire off a HANDLE_LIMIT_CHANGED task which just NO-OPs"() {
        given:
            testTaskHelper.resetTasks()

            def profileId = 1L

            def limitChangedEvent = LimitChangedEvent.builder()
                .limitKey(LimitKey.PIX_LIMIT_PERSONAL_DAYTIME.name())
                .type(LimitChangedType.EXPIRED)
                .profileId(profileId)
                .eventUuid(UUID.randomUUID().toString())
                .currency(SiteCurrency.JPY)
                .build()
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.LIMIT_CHANGED_EVENT, limitChangedEvent.eventUuid, limitChangedEvent)
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.HANDLE_LIMIT_CHANGED_EVENT.name(), null, 5)

            List<Task> handleLimitChangeTasks = testTaskHelper.getTasks(TaskType.HANDLE_LIMIT_CHANGED_EVENT.name(), WkpTwTaskParams.WKP_SUB_TYPE)
            assert handleLimitChangeTasks.size() == 1
            assert handleLimitChangeTasks.getFirst().getStatus() == 'DONE'

            List<Task> excessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.EXCESS_MONEY_CHECK.name(), null)
            assert excessMoneyCheckTasks.size() == 0

            List<Task> recurringExcessMoneyCheckTasks = testTaskHelper.getTasks(TaskType.RECURRING_EXCESS_MONEY_CHECK.name(), null)
            assert recurringExcessMoneyCheckTasks.size() == 0
    }
}
