package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.query.GetAvailableFundsQuery
import com.wise.balance.interfaces.response.AvailableFundsResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.InvestmentStateValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.OwnershipValue
import org.awaitility.core.ConditionTimeoutException

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.verify
import static org.mockito.Mockito.verifyNoInteractions
import static org.mockito.Mockito.when

class NearHoldLimitPipelineIntegrationTest extends BaseIntegrationSpec {

    private static final Long PROFILE_ID = 125L
    private static final SiteCurrency LIMIT_CURRENCY = SiteCurrency.SGD
    private static final BigDecimal AVAILABLE_FUNDS_CLOSE_TO_LIMIT = BigDecimal.valueOf(19000L)
    private static final BigDecimal AVAILABLE_FUNDS_NOT_CLOSE_TO_LIMIT = BigDecimal.valueOf(17000L)
    private static final BigDecimal AVAILABLE_FUNDS_ABOVE_LIMIT = BigDecimal.valueOf(21000L)
    private static final BigDecimal LIMIT_AMOUNT = BigDecimal.valueOf(20000L)

    def setup() {
        testTaskHelper.makeDelayedTasksInstant()
    }

    def "Verify full pipeline for a deposit event where funds held is near the hold limit"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(PROFILE_ID)
            def profile = aSingaporeanProfile(PROFILE_ID)
            doReturn(profile).when(profileClient).getProfileById(eq(PROFILE_ID))
            doReturn(false).when(features).assignForProfile("exclude-sg-divested-profiles", profile.id)
            doReturn(List.of()).when(profileClient).getDuplicatesForProfile(PROFILE_ID)
            doReturn(getAvailableFundsResponse(new MoneyValue(AVAILABLE_FUNDS_CLOSE_TO_LIMIT, LIMIT_CURRENCY)))
                .when(balanceClient).getAvailableFunds(PROFILE_ID, availableFundsQuery)
            mockSingaporeLimitProviderResponse()
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.NEAR_HOLD_LIMIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        then:
            verify(notificationServiceClient).sendNotification(argThat { it ->
                it.notificationId == "sg-hold-excess-money-restriction-alert"
                    && it.userId == 1L
                    && it.payload.holdState == "NEAR_LIMIT"
                    && it.payload.limitAmount == "20,000"
            })
    }

    def "Verify full pipeline for a deposit event where funds held is near the hold limit and then above the limit after 24 hours"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(PROFILE_ID)
            def profile = aSingaporeanProfile(PROFILE_ID)
            doReturn(profile).when(profileClient).getProfileById(eq(PROFILE_ID))
            doReturn(false).when(features).assignForProfile("exclude-sg-divested-profiles", profile.id)
            doReturn(List.of()).when(profileClient).getDuplicatesForProfile(PROFILE_ID)
            when(balanceClient.getAvailableFunds(PROFILE_ID, availableFundsQuery))
                .thenReturn(getAvailableFundsResponse(new MoneyValue(AVAILABLE_FUNDS_CLOSE_TO_LIMIT, LIMIT_CURRENCY)))
                .thenReturn(getAvailableFundsResponse(new MoneyValue(AVAILABLE_FUNDS_ABOVE_LIMIT, LIMIT_CURRENCY)))
            mockSingaporeLimitProviderResponse()
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.NEAR_HOLD_LIMIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        then:
            verifyNoInteractions(notificationServiceClient)
    }

    def "Verify full pipeline for a deposit event where funds held is not near the hold limit"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(PROFILE_ID)
            def profile = aSingaporeanProfile(PROFILE_ID)
            doReturn(profile).when(profileClient).getProfileById(eq(PROFILE_ID))
            doReturn(false).when(features).assignForProfile("exclude-sg-divested-profiles", profile.id)
            doReturn(List.of()).when(profileClient).getDuplicatesForProfile(PROFILE_ID)
            doReturn(getAvailableFundsResponse(new MoneyValue(AVAILABLE_FUNDS_NOT_CLOSE_TO_LIMIT, LIMIT_CURRENCY)))
                .when(balanceClient).getAvailableFunds(PROFILE_ID, availableFundsQuery)
            mockSingaporeLimitProviderResponse()
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.NEAR_HOLD_LIMIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        then:
            thrown(ConditionTimeoutException)
    }

    def "Verify full pipeline for a deposit event where funds held is over the hold limit"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(PROFILE_ID)
            def profile = aSingaporeanProfile(PROFILE_ID)
            doReturn(profile).when(profileClient).getProfileById(eq(PROFILE_ID))
            doReturn(false).when(features).assignForProfile("exclude-sg-divested-profiles", profile.id)
            doReturn(List.of()).when(profileClient).getDuplicatesForProfile(PROFILE_ID)
            doReturn(getAvailableFundsResponse(new MoneyValue(BigDecimal.valueOf(21000L), LIMIT_CURRENCY)))
                .when(balanceClient).getAvailableFunds(PROFILE_ID, availableFundsQuery)
            mockSingaporeLimitProviderResponse()
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.NEAR_HOLD_LIMIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        then:
            thrown(ConditionTimeoutException)
    }

    def "Verify full pipeline for a deposit event where profile is excluded from near hold limit process"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            depositEvent.setProfileId(PROFILE_ID)
            def profile = aSingaporeanProfile(PROFILE_ID)
            doReturn(profile).when(profileClient).getProfileById(eq(PROFILE_ID))
            doReturn(true).when(features).assignForProfile("exclude-sg-divested-profiles", profile.id)
            mockSingaporeLimitProviderResponse()
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
        and:
            testTaskHelper.waitForTaskToFinish(TaskType.NEAR_HOLD_LIMIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        then:
            thrown(ConditionTimeoutException)
    }

    def getAvailableFundsQuery() {
        GetAvailableFundsQuery.builder()
            .currency(LIMIT_CURRENCY)
            .allowOtherCurrencies(true)
            .ignoreConversionFees(true)
            .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
            .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .ownerships(List.of(OwnershipValue.OWNER))
            .build()
    }

    def aSingaporeanProfile(Long profileId) {
        PersonalProfile.builder()
            .id(profileId)
            .userId(1L)
            .address(AddressFactory.aSingaporeanAddress())
            .email("jane.doe@example.com")
            .firstName("Jane")
            .lastName("Doe")
            .build()
    }

    def getAvailableFundsResponse(MoneyValue amount) {
        return new AvailableFundsResponse(amount, new MoneyValue(BigDecimal.ZERO, LIMIT_CURRENCY), amount, List.of())
    }

    void mockSingaporeLimitProviderResponse() {
        doReturn(LIMIT_AMOUNT).when(singaporeLimitProvider).getLimitAmount(any(Profile))
        doReturn(LIMIT_AMOUNT).when(singaporeLimitProvider).getTargetBalanceAmountAfterExcessRefund(any(Profile))
        doReturn(LIMIT_CURRENCY).when(singaporeLimitProvider).getLimitCurrency()
    }
}
