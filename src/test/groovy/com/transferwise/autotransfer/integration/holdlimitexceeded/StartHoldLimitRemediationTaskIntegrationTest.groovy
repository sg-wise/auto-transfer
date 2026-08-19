package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceLedgerEntryValue
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

import static org.mockito.ArgumentMatchers.any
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
        ClockHolder.setClock(Clock.systemUTC())
    }

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Deposit Event for Malaysia profile"() {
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

    def "Verify StartHoldLimitRemediationDelayedTask queued for Singapore profile with feature enabled"() {
        given:
            def profileId = 126L
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(profileId)
            depositEvent.getTarget().getAmount().setCurrency(SiteCurrency.SGD)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.SG)
            mockSingaporeLimitProviderResponse()
            def zoneId = ZoneId.of("Asia/Singapore")
            def currentDateTime = ZonedDateTime.of(LocalDateTime.of(2025, 3, 9, 2, 0, 0), zoneId)
            ClockHolder.setClock(Clock.fixed(currentDateTime.toInstant(), zoneId))
        and: "profile is Singaporean"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "feature flag is enabled"
            doReturn(true).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        and: "total balance is over the SGD limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to SGD"
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and: "schedule startHoldLimitRemediationDelayedTask"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION_DELAYED.name(), null, 1)
        and: "schedule startHoldLimitRemediationTask eventually"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        and: "excessMoneyTask is not scheduled"
            def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            excessMoneyTask.size() == 0
        then:
            thrown(ConditionTimeoutException) // Waiting for the excess_money_check task to be scheduled
            def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

            startHoldLimitRemediationCommand.profileId() == profileId
            startHoldLimitRemediationCommand.launchpadTaskAmountValue() == 5000L // excess money equivalent and not deposit amount
            startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == SiteCurrency.SGD
            startHoldLimitRemediationCommand.transferId() == Long.valueOf(depositEvent.getChannel().getReferenceId())
            BalanceLedgerEntryValue balanceLedgerEntryValue = (BalanceLedgerEntryValue) depositEvent.getTarget()
            startHoldLimitRemediationCommand.depositEventBalanceId() == balanceLedgerEntryValue.getBalanceId()
            startHoldLimitRemediationCommand.depositEventGroupId() == balanceLedgerEntryValue.getGroupId()
            startHoldLimitRemediationCommand.reservationIdempotencyId() == UUID.nameUUIDFromBytes(("sg-remediation-" + profileId + "-" + "09-03-2025").getBytes(StandardCharsets.UTF_8)).toString()
    }

    def "Verify ExcessMoneyCheck task queued for Singapore profile with feature disabled"() {
        given:
            def profileId = 127L
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(profileId)
            depositEvent.getTarget().getAmount().setCurrency(SiteCurrency.SGD)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.SG)
            mockSingaporeLimitProviderResponse()
        and: "profile is Singaporean"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "feature flag is disabled"
            doReturn(false).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        and: "total balance is over the SGD limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to SGD"
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and: "schedule excessMoneyTask"
            def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        and: "startHoldLimitRemediationTask is not scheduled"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION_DELAYED.name(), null, 1)
            startHoldLimitRemediationTask.size() == 0
        then:
            thrown(ConditionTimeoutException) // Waiting for the start_hold_limit_remediation_delayed task to be scheduled
            excessMoneyTask.size() == 1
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
            description                     | addressCountry | balanceAmount || shouldExcessMoneyTask
            "profile country has no limits" | Country.IN     | 25000L        || false
            "balance is below the limit"    | Country.MY     | 19000L        || false
            "profile country is not MY"     | Country.SG     | 25000L        || true
    }

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Profile Updated Event for Malaysia profile"() {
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

    def "Verify StartHoldLimitRemediationTask queued for Singapore profile updated event with feature enabled"() {
        given:
            def profileId = 128L
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.IN, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.SG, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
            mockSingaporeLimitProviderResponse()
        and: "profile is Singaporean"
            doReturn(newProfile).when(profileClient).getProfileById(profileId)
        and: "feature flag is enabled"
            doReturn(true).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        and: "total balance is over the SGD limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to SGD"
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        and: "schedule startHoldLimitRemediationDelayedTask"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION_DELAYED.name(), null, 1)
        and: "schedule startHoldLimitRemediationTask eventually"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        and: "excessMoneyTask is not scheduled"
            def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            excessMoneyTask.size() == 0
        then:
            thrown(ConditionTimeoutException) // Waiting for the excess_money_check task to be scheduled
            def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

            startHoldLimitRemediationCommand.profileId() == profileId
            startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == SiteCurrency.SGD
            startHoldLimitRemediationCommand.transferId() == null
            startHoldLimitRemediationCommand.depositEventBalanceId() == null
            startHoldLimitRemediationCommand.depositEventGroupId() == null
    }

    def "Verify ExcessMoneyCheck task queued for Singapore profile updated event with feature disabled"() {
        given:
            def profileId = 129L
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.IN, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.SG, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
        and: "profile is Singaporean"
            doReturn(newProfile).when(profileClient).getProfileById(profileId)
        and: "feature flag is disabled"
            doReturn(false).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        and: "total balance is over the SGD limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to SGD"
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        and: "schedule excessMoneyTask"
            def excessMoneyTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        and: "startHoldLimitRemediationDelayedTask is not scheduled"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION_DELAYED.name(), null, 1)
            startHoldLimitRemediationTask.size() == 0
        then:
            thrown(ConditionTimeoutException) // Waiting for the start_hold_limit_remediation task to be scheduled
            excessMoneyTask.size() == 1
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
            description                              | updatedField      | newAddressCountry | balanceAmount || shouldExcessMoneyTask
            "updated field not address"              | "other.field"     | Country.MY        | 25000L        || false
            "address change to non limit country"    | "address.country" | Country.GB        | 25000L        || false
            "address change not to MY"               | "address.country" | Country.SG        | 25000L        || true
            "balance below limit"                    | "address.country" | Country.MY        | 19000L        || false
    }

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Reservation Release Event"() {
        given:
            def profileId = 125L
            def reservationReleaseEvent = EventFactory.aReservationReleaseEvent()
            reservationReleaseEvent.setProfileId(profileId)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationReleaseEvent.transactionId).build())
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
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(reservationId).closingReason(reason).build())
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
            "not refund to transfer reservation release" | Country.MY     | 20001L        | 111L          | HoldLimitBreachClosingReason.REFUND_TO_SENDER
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

    def "Verify HoldLimitReservationRelease task queued for Singapore profile with INVESTED state and feature enabled"() {
        given:
            def profileId = 130L
            def balanceId = 999L
            def investmentStateChangeEvent = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            investmentStateChangeEvent.setProfileId(profileId)
            investmentStateChangeEvent.setBalanceId(balanceId)
            investmentStateChangeEvent.setNewState("INVESTED")
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.SG)
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(111L).build())
        and: "profile is Singaporean"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "feature flag is enabled"
            doReturn(true).when(features).assignForProfile(eq("investment_state_change_event_hold_remediation_check"), eq(profileId))
            doReturn(true).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        and: "profile does not have excess money (invested the excess)"
            doReturn(false).when(getExcessMoney).exists(profileId)
        and: "balance exists for the profile"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2000L), SiteCurrency.SGD, balanceId))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "balance is STANDARD type (not a JAR)"
            doReturn(Optional.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2000L), SiteCurrency.SGD, balanceId))).when(balanceClient).getBalance(eq(profileId), eq(balanceId))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, investmentStateChangeEvent.profileId, investmentStateChangeEvent)
        and: "schedule holdLimitReservationReleaseTask"
            def reservationReleaseTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        then:
            reservationReleaseTask.size() == 1
    }

    def "Verify HoldLimitReservationRelease task NOT queued for Singapore profile with INVESTED state when balance is SAVINGS (JAR)"() {
        given:
            def profileId = 134L
            def balanceId = 999L
            def investmentStateChangeEvent = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            investmentStateChangeEvent.setProfileId(profileId)
            investmentStateChangeEvent.setBalanceId(balanceId)
            investmentStateChangeEvent.setNewState("INVESTED")
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.SG)
            holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(111L).build())
        and: "profile is Singaporean"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "feature flag is enabled"
            doReturn(true).when(features).assignForProfile(eq("investment_state_change_event_hold_remediation_check"), eq(profileId))
            doReturn(true).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        and: "profile does not have excess money"
            doReturn(false).when(getExcessMoney).exists(profileId)
        and: "balance is SAVINGS type (JAR)"
            def savingsBalance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2000L), SiteCurrency.SGD, balanceId)
            savingsBalance.setType(BalanceTypeValue.SAVINGS.name())
            doReturn(Optional.of(savingsBalance)).when(balanceClient).getBalance(eq(profileId), eq(balanceId))
        and: "balance exists for the profile"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2000L), SiteCurrency.SGD, balanceId))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, investmentStateChangeEvent.profileId, investmentStateChangeEvent)
        and: "schedule holdLimitReservationReleaseTask"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        then: "holdLimitReservationReleaseTask is NOT scheduled because balance is a JAR"
            thrown(ConditionTimeoutException)
    }

    def "Verify StartHoldLimitRemediationTask queued for Singapore profile with NOT_INVESTED state and feature enabled"() {
        given:
            def profileId = 131L
            def balanceId = 999L
            def investmentStateChangeEvent = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            investmentStateChangeEvent.setProfileId(profileId)
            investmentStateChangeEvent.setBalanceId(balanceId)
            investmentStateChangeEvent.setNewState("NOT_INVESTED")
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.SG)
            mockSingaporeLimitProviderResponse()
        and: "profile is Singaporean"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "feature flag is enabled"
            doReturn(true).when(features).assignForProfile(eq("investment_state_change_event_hold_remediation_check"), eq(profileId))
            doReturn(true).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        and: "balance exists for the profile"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD, balanceId))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, investmentStateChangeEvent.profileId, investmentStateChangeEvent)
        and: "schedule startHoldLimitRemediationTask"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 10)
        then:
            def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

            startHoldLimitRemediationCommand.profileId() == profileId
            startHoldLimitRemediationCommand.launchpadTaskAmountValue() == 5000
            startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == SiteCurrency.SGD
            startHoldLimitRemediationCommand.transferId() == null
            startHoldLimitRemediationCommand.depositEventBalanceId() == null
            startHoldLimitRemediationCommand.depositEventGroupId() == null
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
            doReturn(sgFeatureEnabled).when(features).assignForProfile(eq("sg-hold-limit-remediation"), eq(profileId))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, investmentStateChangeEvent.profileId, investmentStateChangeEvent)
        and:
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        then: "startHoldLimitRemediationTask is not scheduled"
            thrown(ConditionTimeoutException)
        where:
            description                              | newState       | profileCountry | hasExcessMoney | featureEnabled | sgFeatureEnabled
            "state is INVESTED for MY profile"      | "INVESTED"     | Country.MY     | true           | true           | false
            "SG profile without SG feature enabled"  | "NOT_INVESTED" | Country.SG     | true           | true           | false
            "no excess money"                        | "NOT_INVESTED" | Country.MY     | false          | true           | false
            "feature flag is disabled"               | "NOT_INVESTED" | Country.MY     | true           | false          | false
    }

    def "Verify StartHoldLimitRemediationTask queued for a qualifying Movement Event with excess money"() {
        given:
            def profileId = 132L
            def movementEvent = EventFactory.aMovementEvent()
            movementEvent.setProfileId(profileId)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
        and: "profile is Malaysian"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "profile has excess money"
            doReturn(true).when(getExcessMoney).exists(profileId)
        and: "total balance is over the MYR limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to MYR"
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_MONEY_MOVED_EVENT_TOPIC, movementEvent.stepId, movementEvent)
        and: "schedule startHoldLimitRemediationTask"
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
        then:
            def startHoldLimitRemediationCommand = jsonConverter.toObject(startHoldLimitRemediationTask[0].getData(), StartHoldLimitRemediationCommand.class)

            startHoldLimitRemediationCommand.profileId() == profileId
            startHoldLimitRemediationCommand.launchpadTaskAmountValue() == movementEvent.getTarget().getAmount().getValue()
            startHoldLimitRemediationCommand.launchpadTaskAmountCurrency() == movementEvent.getTarget().getAmount().getCurrency()
            startHoldLimitRemediationCommand.transferId() == Long.valueOf(movementEvent.getChannel().getReferenceId())
            BalanceLedgerEntryValue balanceLedgerEntryValue = (BalanceLedgerEntryValue) movementEvent.getTarget()
            startHoldLimitRemediationCommand.depositEventBalanceId() == balanceLedgerEntryValue.getBalanceId()
            startHoldLimitRemediationCommand.depositEventGroupId() == balanceLedgerEntryValue.getGroupId()
            startHoldLimitRemediationCommand.reservationIdempotencyId() == "movement-event-" + movementEvent.getTransactionId()
    }

    def "Verify HoldLimitReservationReleaseTask queued for a qualifying Movement Event without excess money"() {
        given:
            def profileId = 133L
            def movementEvent = EventFactory.aMovementEvent()
            movementEvent.setProfileId(profileId)
            def profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
            HoldLimitBreach holdLimitBreach = holdLimitBreachRepository.save(HoldLimitBreach.builder().profileId(profileId).balanceReservationId(999L).build())
        and: "profile is Malaysian"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "profile does not have excess money"
            doReturn(false).when(getExcessMoney).exists(profileId)
        and: "total balance is below the MYR limit"
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(19000L), SiteCurrency.MYR))).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "convert to MYR"
            rateClient.addRate(SiteCurrency.MYR, SiteCurrency.MYR, 1.0)
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_MONEY_MOVED_EVENT_TOPIC, movementEvent.stepId, movementEvent)
        and: "schedule holdLimitReservationReleaseTask"
            def reservationReleaseTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name(), null, 1)
        then:
            reservationReleaseTask.size() == 1
            def releaseCommand = jsonConverter.toObject(reservationReleaseTask[0].getData(), HoldLimitReservationReleaseCommand.class)
            releaseCommand.profileId() == profileId
            releaseCommand.reservationReleaseReason() == HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT
    }

    void mockSingaporeLimitProviderResponse() {
        doReturn(BigDecimal.valueOf(20000L)).when(singaporeLimitProvider).getLimitAmount(any(Profile))
        doReturn(BigDecimal.valueOf(20000L)).when(singaporeLimitProvider).getRemediationTriggerAmount(any(Profile))
        doReturn(BigDecimal.valueOf(20000L)).when(singaporeLimitProvider).getTargetBalanceAmountAfterExcessRefund(any(Profile))
        doReturn(SiteCurrency.SGD).when(singaporeLimitProvider).getLimitCurrency()
    }
}
