package com.transferwise.autotransfer.integration


import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceLedgerEntryValue
import com.wise.balance.interfaces.vo.BalanceTypeValue
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class StartHoldLimitRemediationTaskIntegrationTest extends BaseIntegrationSpec {
    // This test checks whether the StartHoldLimitRemediationTask is scheduled correctly when needed with the correct StartHoldLimitRemediationCommand.
    // The integration test checking the working of the pipeline is in StartHoldLimitRemediationIntegrationTest.
    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Deposit Event"() {
        given:
        def profileId = 125L
        def depositEvent = EventFactory.aDepositEvent()
        depositEvent.setProfileId(profileId)
        def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
        and: "profile is Malaysian"
        doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "total balance is over the MYR limit"
        doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to MYR"
        rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        and: "rollout feature flag is enabled"
        doReturn(true).when(features).assignForProfile(eq("myr-hold-limit-remediation-rollout-enabled"), eq(profileId))
        when:
        wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and: "schedule startHoldLimitRemediationTask"
        def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        and: "excessMoneyTask is not scheduled"
        def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        excessMoneyTask.size() == 0
        then:
        thrown(ConditionTimeoutException) // Waiting for the excess_money_check task to be scheduled
        def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

        startHoldLimitRemediationCommand.profileId() == profileId
        startHoldLimitRemediationCommand.launchpadTaskAmountValue() == depositEvent.getTarget().getAmount().getValue()
        startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == depositEvent.getTarget().getAmount().getCurrency()
        startHoldLimitRemediationCommand.transferId() == Long.valueOf(depositEvent.getChannel().getReferenceId())
        BalanceLedgerEntryValue balanceLedgerEntryValue = (BalanceLedgerEntryValue) depositEvent.getTarget()
        startHoldLimitRemediationCommand.depositEventBalanceId() == balanceLedgerEntryValue.getBalanceId()
        startHoldLimitRemediationCommand.depositEventGroupId() == balanceLedgerEntryValue.getGroupId()
        startHoldLimitRemediationCommand.reservationIdempotencyId() == depositEvent.getTransactionId()
    }

    @Unroll
    def "Verify StartHoldLimitRemediationTask not queued for a unqualifying Deposit Event: #description"() {
        given:
        def profileId = 125L
        def depositEvent = EventFactory.aDepositEvent()
        depositEvent.setProfileId(profileId)
        def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: addressCountry)
        and:
        doReturn(profile).when(profileClient).getProfileById(profileId)
        and:
        doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(balanceAmount), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and:
        rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        rateClient.addRate(SiteCurrency.MYR, SiteCurrency.SGD, 1.0)
        and:
        doReturn(featureEnabled).when(features).assignForProfile(eq("myr-hold-limit-remediation-rollout-enabled"), eq(profileId))
        when:
        wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and: "schedule startHoldLimitRemediationTask"
        testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        and: "excessMoneyTask is scheduled when the profile is eligible for excess money check"
        if (shouldExcessMoneyTask) {
            def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            excessMoneyTask.size() == 1
        } else {
            def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            excessMoneyTask.size() == 0
        }
        then: "startHoldLimitRemediationTask is not scheduled"
        thrown(ConditionTimeoutException) // Waiting for the start_hold_limit_remediation task to be scheduled
        where:
        description                     | addressCountry | balanceAmount | featureEnabled || shouldExcessMoneyTask
        "profile country has no limits" | Country.IN     | 25000L        | true           || false
        "balance is below the limit"    | Country.MY     | 19000L        | true           || false
        "feature flag is disabled"      | Country.MY     | 25000L        | false          || true
        "profile country is not MY"     | Country.SG     | 25000L        | true           || true
    }

}
