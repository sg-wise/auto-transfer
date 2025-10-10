package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceLedgerEntryValue
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import java.time.LocalDateTime

import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class StartHoldLimitRemediationTaskIntegrationTest extends BaseIntegrationSpec {
    // This test checks whether the StartHoldLimitRemediationTask is scheduled correctly when needed with the correct StartHoldLimitRemediationCommand.
    // The integration test checking the working of the pipeline is in StartHoldLimitRemediationIntegrationTest.
    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def setup() {
        testTaskHelper.makeDelayedTasksInstant()
    }

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
    }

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
            startHoldLimitRemediationCommand.reservationIdempotencyId() == "deposit-event-" + depositEvent.getTransactionId()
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

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Profile Updated Event"() {
        given:
            def profileId = 125L
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.IN, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
        and: "profile is Malaysian"
            doReturn(newProfile).when(profileClient).getProfileById(newProfile.getId())
        and: "total balance is over the MYR limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to MYR"
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        and: "rollout feature flag is enabled"
            doReturn(true).when(features).isEnabledForProfile(eq("myr-hold-limit-remediation-rollout-enabled"), eq(profileId))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        and: "schedule startHoldLimitRemediationTask"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        and: "excessMoneyTask is not scheduled"
            def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            excessMoneyTask.size() == 0
        then:
            thrown(ConditionTimeoutException) // Waiting for the excess_money_check task to be scheduled
            def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

            startHoldLimitRemediationCommand.profileId() == profileId
            startHoldLimitRemediationCommand.launchpadTaskAmountValue() == BigDecimal.valueOf(5100L) // Assuming the MYR limit is 20000 (excess money after transfer is 19900 - for fx fluctuation) and the balance is 25000
            startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == SiteCurrency.MYR // based on new country
            startHoldLimitRemediationCommand.transferId() == null
            startHoldLimitRemediationCommand.depositEventBalanceId() == null
            startHoldLimitRemediationCommand.depositEventGroupId() == null
            startHoldLimitRemediationCommand.reservationIdempotencyId() == "profile-update-event-" + profileId + profileUpdatedEvent.getNewProfile().getUpdatedAt()
    }

    @Unroll
    def "Verify StartHoldLimitRemediationTask not queued for a unqualifying Profile Updated Event: #description"() {
        given:
            def profileId = 125L
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.IN, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
        and:
            doReturn(newProfile).when(profileClient).getProfileById(profileId)
        and:
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(balanceAmount), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and:
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.SGD, 1.0)
        and:
            doReturn(featureEnabled).when(features).isEnabledForProfile(eq("myr-hold-limit-remediation-rollout-enabled"), eq(profileId))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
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
            description                              | updatedField      | newAddressCountry | balanceAmount | featureEnabled || shouldExcessMoneyTask
            "updated field not address"              | "other.field"     | Country.MY        | 25000L        | true           || false
            "address change to non limit country"    | "address.country" | Country.GB        | 25000L        | true           || false
            "address change not to MY"               | "address.country" | Country.SG        | 25000L        | true           || true
            "feature flag not enabled - above limit" | "address.country" | Country.MY        | 25000L        | false          || true
            "feature flag not enabled - below limit" | "address.country" | Country.MY        | 19000L        | false          || true
            "balance below limit"                    | "address.country" | Country.MY        | 19000L        | true           || false
    }

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Reservation Release Event"() {
        given:
            def profileId = 125L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationReleaseEvent.transactionId).build())
        and: "profile is Malaysian"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "total balance is over the MYR limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(20001L), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to MYR"
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
        and: "schedule startHoldLimitRemediationTask"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        then:
            def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

            startHoldLimitRemediationCommand.profileId() == profileId
            startHoldLimitRemediationCommand.launchpadTaskAmountValue() == reservationReleaseEvent.getTarget().getAmount().getValue()
            startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == reservationReleaseEvent.getTarget().getAmount().getCurrency()
            startHoldLimitRemediationCommand.transferId() == Long.valueOf(reservationReleaseEvent.getChannel().getReferenceId())
            BalanceLedgerEntryValue balanceLedgerEntryValue = (BalanceLedgerEntryValue) reservationReleaseEvent.getTarget()
            startHoldLimitRemediationCommand.depositEventBalanceId() == balanceLedgerEntryValue.getBalanceId()
            startHoldLimitRemediationCommand.depositEventGroupId() == balanceLedgerEntryValue.getGroupId()
            startHoldLimitRemediationCommand.reservationIdempotencyId() == "reservation-release-event-" + reservationReleaseEvent.getTransactionId()
    }

    @Unroll
    def "Verify StartHoldLimitRemediationTask not queued for a unqualifying Reservation Release Event: #description"() {
        given:
            def profileId = 125L
            def transactionId = 111L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            reservationReleaseEvent.setTransactionId(transactionId)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: addressCountry)
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).closingReason(reason).build())
        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and:
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(balanceAmount), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and:
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.SGD, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_RESERVATION_RELEASE_EVENT_TOPIC, reservationReleaseEvent.stepId, reservationReleaseEvent)
        and: "schedule startHoldLimitRemediationTask"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        then: "startHoldLimitRemediationTask is not scheduled"
            thrown(ConditionTimeoutException) // Waiting for the start_hold_limit_remediation task to be scheduled
        where:
            description                                  | addressCountry | balanceAmount | reservationId | reason
            "profile country has no limits"              | Country.IN     | 20001L        | 999L          | null
            "balance is below the limit"                 | Country.MY     | 20000L        | 999L          | null
            "excess balance rule is not MY"              | Country.SG     | 20001L        | 999L          | null
            "not refund to transfer reservation release" | Country.MY     | 20001L        | 111L          | LaunchpadTaskClosingReason.REFUND_TO_SENDER
    }

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Investment State Change Event"() {
        given:
            def profileId = 125L
            def balanceId = 999L
            def investmentStateChangeEvent = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            investmentStateChangeEvent.setProfileId(profileId)
            investmentStateChangeEvent.setBalanceId(balanceId)
            investmentStateChangeEvent.setNewState("NOT_INVESTED")
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
        and: "profile is Malaysian"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "profile has excess money"
            def excessMoney = new ExcessMoney(null, new MoneyValue(BigDecimal.valueOf(5100L), SiteCurrency.MYR), new MoneyValue(BigDecimal.valueOf(5100L), SiteCurrency.MYR), profile)
            doReturn(true).when(getExcessMoney).exists(profileId)
            doReturn(Optional.of(excessMoney)).when(getExcessMoney).execute(eq(profileId), eq(SiteCurrency.MYR))
        and: "balance exists for the profile"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR, balanceId))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "feature flag is enabled"
            doReturn(true).when(features).assignForProfile(eq("investment_state_change_event_hold_remediation_check"), eq(profileId))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, investmentStateChangeEvent.profileId, investmentStateChangeEvent)
        and: "schedule startHoldLimitRemediationTask"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 10)
        then:
            def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

            startHoldLimitRemediationCommand.profileId() == profileId
            startHoldLimitRemediationCommand.launchpadTaskAmountValue() == excessMoney.getExcessAmount().getValue()
            startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == excessMoney.getExcessAmount().getCurrency()
            startHoldLimitRemediationCommand.transferId() == null
            startHoldLimitRemediationCommand.depositEventBalanceId() == null
            startHoldLimitRemediationCommand.depositEventGroupId() == null
            startHoldLimitRemediationCommand.reservationIdempotencyId() == "investment-state-change-" + profileId + "-" + balanceId + "-" + investmentStateChangeEvent.changedAt.toEpochMilli()
    }

    @Unroll
    def "Verify StartHoldLimitRemediationTask not queued for a unqualifying Investment State Change Event: #description"() {
        given:
            def profileId = 125L
            def balanceId = 999L
            def investmentStateChangeEvent = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            investmentStateChangeEvent.setProfileId(profileId)
            investmentStateChangeEvent.setBalanceId(balanceId)
            investmentStateChangeEvent.setNewState(newState)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: profileCountry)
        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and:
            if (hasExcessMoney) {
                def excessMoney = new ExcessMoney(null, new MoneyValue(BigDecimal.valueOf(5100L), SiteCurrency.MYR), new MoneyValue(BigDecimal.valueOf(5100L), SiteCurrency.MYR), profile)
                doReturn(true).when(getExcessMoney).exists(profileId)
                doReturn(Optional.of(excessMoney)).when(getExcessMoney).execute(eq(profileId), eq(SiteCurrency.MYR))
            } else {
                doReturn(false).when(getExcessMoney).exists(profileId)
            }
        and:
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR, balanceId))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and:
            doReturn(featureEnabled).when(features).assignForProfile(eq("investment_state_change_event_hold_remediation_check"), eq(profileId))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, investmentStateChangeEvent.profileId, investmentStateChangeEvent)
        and:
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        then: "startHoldLimitRemediationTask is not scheduled"
            thrown(ConditionTimeoutException)
        where:
            description                      | newState       | profileCountry | hasExcessMoney | featureEnabled
            "state is INVESTED"              | "INVESTED"     | Country.MY     | true           | true
            "profile country is not MY"      | "NOT_INVESTED" | Country.SG     | true           | true
            "no excess money"                | "NOT_INVESTED" | Country.MY     | false          | true
            "feature flag is disabled"       | "NOT_INVESTED" | Country.MY     | true           | false
    }
}
