package com.transferwise.autotransfer.integration

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand
import com.transferwise.autotransfer.model.MissingExcessMoneyRecipientNotificationEvent
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.profile.interfaces.PersonalProfile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_RECIPIENT_ID
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class ExcessMoneyCheckPipelineIntegrationTest extends BaseIntegrationSpec {

    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def "Verify full pipeline for a deposit event with ExcessMoneyCommand"() {
        given:
            def profileId = 125L
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(profileId)
            def profile = aSingaporeanProfile(profileId)
            def excessMoneyRefundDetail = aExcessMoneyRefundAccount(profileId)
            def excessMoneyRefundRecipient = aExcessMoneyRefundRecipient(excessMoneyRefundDetail.recipientId)
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(profile).when(profileClient).getProfileById(eq(profileId))
            doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(false).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(profileId))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "having excess recipient details"
            doReturn(aExcessMoneyRefundAccount(depositEvent.profileId)).when(asiaGatewayClient).getExcessMoneyAccount(eq(profileId))
            doReturn(excessMoneyRefundRecipient).when(accountDetailsClient).getAccount(eq(excessMoneyRefundDetail.recipientId))
        and: "refund quote"
            doReturn(aQuote(profile.id,
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.GBP),
                new MoneyValue(BigDecimal.valueOf(4999),
                    SiteCurrency.SGD), 1.23)
            ).when(quoteClient).newQuote(
                eq(depositEvent.source.amount.currency),
                eq(SiteCurrency.findByCode(excessMoneyRefundRecipient.currency)),
                eq(new BigDecimal("1000.00")),
                eq(profile)
            )
        and: "best refund quote SGD-to-SGD"
            doReturn(
                aQuote(profile.id, new MoneyValue(BigDecimal.valueOf(5000), SiteCurrency.SGD),
                    new MoneyValue(BigDecimal.valueOf(4999), SiteCurrency.SGD), 1.23)
            ).when(quoteClient).newQuote(
                any(), any(), any(), any(), any()
            )
        and: "refund transfer is created & funded"
            doReturn(9999L).when(publicTransferClient).createTransfer(any(), any(), any(), any(), any(), any(), any())
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(eq(9999L))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and: "f.SGD refunds at EOD, excess money transfer task will be queued"
            def excessMoneyCheckPipelineTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        and:
            def startHoldLimitRemediationTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.START_HOLD_LIMIT_REMEDIATION.name(), null, 1)
            startHoldLimitRemediationTask.size() == 0
        then:
            thrown(ConditionTimeoutException)
            excessMoneyCheckPipelineTask[0].getData() == jsonConverter.fromObjectToBytes(new ExcessMoneyCheckCommand(depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency(), depositEvent.getCreationTime()))
    }

    def "Verify full pipeline for a profile Updated event with ExcessMoneyCommand"() {
        given:
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def profileId = 1L
            def oldProfile = ProfileFactory.aProfileWithProperties([country: Country.IN, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([country: Country.SG, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
            def excessMoneyRefundDetail = aExcessMoneyRefundAccount(profileId)
            def excessMoneyRefundRecipient = aExcessMoneyRefundRecipient(excessMoneyRefundDetail.recipientId)
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(newProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(false).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(profileId))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "having excess recipient details"
            doReturn(aExcessMoneyRefundAccount(profileId)).when(asiaGatewayClient).getExcessMoneyAccount(eq(profileId))
            doReturn(excessMoneyRefundRecipient).when(accountDetailsClient).getAccount(eq(excessMoneyRefundDetail.recipientId))
        and: "refund quote"
            doReturn(aQuote(profileId,
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.GBP),
                new MoneyValue(BigDecimal.valueOf(4999),
                    SiteCurrency.SGD), 1.23)
            ).when(quoteClient).newQuote(
                eq(SiteCurrency.SGD),
                eq(SiteCurrency.findByCode(excessMoneyRefundRecipient.currency)),
                eq(new BigDecimal("1000.00")),
                eq(newProfile)
            )
        and: "best refund quote SGD-to-SGD"
            doReturn(
                aQuote(profileId, new MoneyValue(BigDecimal.valueOf(5000), SiteCurrency.SGD),
                    new MoneyValue(BigDecimal.valueOf(4999), SiteCurrency.SGD), 1.23)
            ).when(quoteClient).newQuote(
                any(), any(), any(), any(), any()
            )
        and: "refund transfer is created & funded"
            doReturn(9999L).when(publicTransferClient).createTransfer(any(), any(), any(), any(), any(), any(), any())
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(eq(9999L))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        and: "f.SGD refunds at EOD, excess money transfer task will be queued"
            def excessMoneyCheckPipelineTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then:
            noExceptionThrown()
            excessMoneyCheckPipelineTask
            excessMoneyCheckPipelineTask[0].getData() == jsonConverter.fromObjectToBytes(new ExcessMoneyCheckCommand(profileId, SiteCurrency.SGD, newProfile.getUpdatedAt().toInstant(ZoneOffset.UTC)))
    }

    def "Verify full pipeline for a investedBalanceInvestmentStateChange event with ExcessMoneyCommand"() {
        given:
            def investedBalanceInvestmentStateChangeEvent = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            investedBalanceInvestmentStateChangeEvent.setNewState("NOT_INVESTED")
            def profileId = 124L
            investedBalanceInvestmentStateChangeEvent.setProfileId(profileId)
            def profile = aSingaporeanProfile(profileId)
            def excessMoneyRefundDetail = aExcessMoneyRefundAccount(profileId)
            def excessMoneyRefundRecipient = aExcessMoneyRefundRecipient(excessMoneyRefundDetail.recipientId)
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(profile).when(profileClient).getProfileById(eq(profileId))
            doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(false).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(profileId))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "having excess recipient details"
            doReturn(aExcessMoneyRefundAccount(profileId)).when(asiaGatewayClient).getExcessMoneyAccount(eq(profileId))
            doReturn(excessMoneyRefundRecipient).when(accountDetailsClient).getAccount(eq(excessMoneyRefundDetail.recipientId))
        and: "refund quote"
            doReturn(aQuote(profile.id,
                new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.GBP),
                new MoneyValue(BigDecimal.valueOf(4999),
                    SiteCurrency.SGD), 1.23)
            ).when(quoteClient).newQuote(
                eq(SiteCurrency.SGD),
                eq(SiteCurrency.findByCode(excessMoneyRefundRecipient.currency)),
                eq(new BigDecimal("1000.00")),
                eq(profile)
            )
        and: "best refund quote SGD-to-SGD"
            doReturn(
                aQuote(profile.id, new MoneyValue(BigDecimal.valueOf(5000), SiteCurrency.SGD),
                    new MoneyValue(BigDecimal.valueOf(4999), SiteCurrency.SGD), 1.23)
            ).when(quoteClient).newQuote(
                any(), any(), any(), any(), any()
            )
        and: "refund transfer is created & funded"
            doReturn(9999L).when(publicTransferClient).createTransfer(any(), any(), any(), any(), any(), any(), any())
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(eq(9999L))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, profileId, investedBalanceInvestmentStateChangeEvent)
        and: "f.SGD refunds at EOD, excess money transfer task will be queued"
            def excessMoneyCheckPipelineTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then:
            noExceptionThrown()
            def excessMoneyCheckCommand = jsonConverter.toObject(excessMoneyCheckPipelineTask[0].getData(), ExcessMoneyCheckCommand.class)
            excessMoneyCheckCommand.profileId() == profileId
            excessMoneyCheckCommand.excessMoneyCheckCurrency() == SiteCurrency.SGD
            excessMoneyCheckCommand.excessMoneyCheckTime() == investedBalanceInvestmentStateChangeEvent.getChangedAt().truncatedTo(ChronoUnit.MILLIS)
    }

    @Unroll
    def "Verify full pipeline for investedBalanceInvestmentStateChange is not started for conditions"() {
        given:
            def investedBalanceInvestmentStateChangeEvent = EventFactory.aInvestedBalanceInvestmentStateChangeEvent()
            investedBalanceInvestmentStateChangeEvent.setNewState(newState)
            def profile = aSingaporeanProfile(investedBalanceInvestmentStateChangeEvent.getProfileId())
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(profile).when(profileClient).getProfileById(eq(investedBalanceInvestmentStateChangeEvent.getProfileId()))
            doReturn(shouldExcludeDivestedProfiles).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(investedBalanceInvestmentStateChangeEvent.getProfileId()))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(investedBalanceInvestmentStateChangeEvent.getProfileId()), eq(BALANCE_QUERY))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.INVESTMENT_STATE_CHANGE, investedBalanceInvestmentStateChangeEvent.profileId, investedBalanceInvestmentStateChangeEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        then: "Excess money check task not queued"
            thrown(ConditionTimeoutException)
        where:
            newState       | shouldExcludeDivestedProfiles
            "INVESTED"     | true
            "INVESTED"     | false
            "NOT_INVESTED" | true
    }

    @Unroll
    def "Verify full pipeline for profile Updated event is not started for conditions"() {
        given:
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def profileId = 1L
            def oldProfile = ProfileFactory.aProfileWithProperties([country: Country.MY, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([country: newCountry, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(newProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(shouldExcludeDivestedProfiles).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(profileId))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        then: "Excess money check task not queued"
            thrown(ConditionTimeoutException)
        where:
            newCountry | shouldExcludeDivestedProfiles
            Country.SG | true
            Country.US | false
    }

    @Unroll
    def "Verify full pipeline for deposit event is not started for conditions"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.getProfileId()
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(profile).when(profileClient).getProfileById(eq(profileId))
            doReturn(shouldExcludeDivestedProfiles).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(profileId))
            doReturn(balanceResponse).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        then: "Excess money check task not queued"
            thrown(ConditionTimeoutException)
        where:
            profile                        | balanceResponse                     | shouldExcludeDivestedProfiles    | description
            aMalaysianProfile(125L)        | balanceValuesListResponse()         | false                            | "Malaysian profile should not trigger task"
            aSingaporeanProfile(125L)      | belowLimitBalanceResponse()         | false                            | "Singaporean profile with balance below 20000 SGD limit"
            aSingaporeanProfile(125L)      | aboveLimitBalanceResponse()         | true                             | "Singaporean profile with balance above 20000 SGD but feature flag enabled"
    }

    def "Verify missing external account task is setup if refunding account hasn't been set up by CST"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 1.0)
            doReturn(aSingaporeanProfile(depositEvent.getProfileId())).when(profileClient).getProfileById(eq(depositEvent.getProfileId()))
            doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(depositEvent.getProfileId())
            doReturn(false).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(depositEvent.getProfileId()))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(depositEvent.getProfileId()), eq(BALANCE_QUERY))
        and: "refund recipient has not been created"
            doReturn(null).when(asiaGatewayClient).getExcessMoneyAccount(anyLong())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "missing external account task was set up"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name(), null, 1)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), WkpTwTaskParams.WKP_SUB_TYPE, 1)
        then:
            noExceptionThrown()
            tasks
            tasks[0].getData() == jsonConverter.fromObjectToBytes(new MissingExcessMoneyRecipientNotificationEvent(depositEvent.getProfileId(), depositEvent.getProfileId(), depositEvent.getTarget().getAmount().getCurrency(), false))
    }

    @Unroll
    def "Verify missing external account task is setup with immediate deactivation set to #shouldshouldDeactivateImmediately based on profileEligibleForshouldDeactivateImmediately"() {
        given:
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def profileId = 1L
            def oldProfile = ProfileFactory.aProfileWithProperties([country: Country.MY, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([country: Country.SG, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 1.0)
            doReturn(profileEligibleForshouldDeactivateImmediately).when(balanceLimitService).profileEligibleForshouldDeactivateImmediately(eq(profileId))
            doReturn(aSingaporeanProfile(profileId)).when(profileClient).getProfileById(eq(profileId))
            doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(profileId)
            doReturn(false).when(features).isEnabledForProfile(eq("exclude-sg-divested-profiles"), eq(profileId))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        and: "refund recipient has not been created"
            doReturn(null).when(asiaGatewayClient).getExcessMoneyAccount(anyLong())
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)

        and: "missing external account task was set up"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MISSING_EXTERNAL_ACCOUNT_NOTIFICATION.name(), null, 10)
        then:
            noExceptionThrown()
            tasks
            tasks[0].getData() == jsonConverter.fromObjectToBytes(new MissingExcessMoneyRecipientNotificationEvent(profileId, profileId, SiteCurrency.SGD, shouldshouldDeactivateImmediately))
        where:
            profileEligibleForshouldDeactivateImmediately  | shouldshouldDeactivateImmediately
            true                                           | true
            false                                          | false
    }

    def aExcessBalanceAccountResponse() {
        AccountResponse.builder()
            .balances([
                new BalanceWithBankDetailsValue(amount: new MoneyValue(BigDecimal.valueOf(25000), SiteCurrency.MYR))
            ])
            .build()
    }

    def balanceValuesListResponse() {
        [BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000), SiteCurrency.MYR, true, true)]
    }

    def aExcessMoneyRefundAccount(profileId) {
        new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: TEST_RECIPIENT_ID)
    }

    def aExcessMoneyRefundRecipient(recipientId) {
        return new Account(id: recipientId, creatorId: 1L, currency: SiteCurrency.MYR.name())
    }

    def aQuote(profileId, source, target, fee) {
        QuoteResponseFactory.aQuoteResponse(
            "quote-1",
            profileId,
            source,
            target,
            fee
        )
    }

    def aSingaporeanProfile(profileId) {
        PersonalProfile.builder()
            .id(profileId)
            .userId(1L)
            .address(AddressFactory.aSingaporeanAddress())
            .email("jane.doe@example.com")
            .firstName("Jane")
            .lastName("Doe")
            .build()
    }

    def aMalaysianProfile(profileId) {
        PersonalProfile.builder()
            .id(profileId)
            .userId(1L)
            .address(AddressFactory.aMalaysianAddress())
            .email("john.doe@example.com")
            .firstName("John")
            .lastName("Doe")
            .build()
    }

    def belowLimitBalanceResponse() {
        [BalanceHelper.makeBalanceValue(BigDecimal.valueOf(15000), SiteCurrency.SGD, true, true)]
    }

    def aboveLimitBalanceResponse() {
        [BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000), SiteCurrency.SGD, true, true)]
    }
}
