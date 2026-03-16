package com.transferwise.autotransfer.integration.jpyladunusedfundstracking

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingResetCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent
import com.transferwise.bankdetails.payment.api.event.Topics
import com.transferwise.bankdetails.payment.api.vo.Money
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import java.time.ZonedDateTime

import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.when

class ResetJpyLadUnusedFundsTrackingTaskIntegrationTest extends BaseIntegrationSpec {

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
        jpyLadUnusedFundsTrackingRepository.deleteAll()
    }

    def "[PaymentStateChangedEvent] should queue ResetJpyLadUnusedFundsTrackingTask when valid JPY ZENGIN payment is completed"() {
        given: "a JP profile"
            def profileId = 125L
            def bankTransactionId = 98765L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.JP])
        and: "a completed payment state changed event for JPY ZENGIN"
            def event = createPaymentStateChangedEvent(profileId, bankTransactionId, "COMPLETED", SiteCurrency.JPY, BigDecimal.valueOf(100000))
        and: "profile client mock"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "BSS client returns ZENGIN source"
            when(bssClient.getSource(bankTransactionId)).thenReturn(Optional.of("JPY_ZENGIN_JSON"))
        and: "feature flag is enabled"
            when(features.isEnabledForProfile("jpy-lad-unused-funds-tracking-enabled", profileId)).thenReturn(true)
        when: "payment state changed event is processed"
            wkpTestService.sendJsonMessage(Topics.PAYMENT_STATE_CHANGED, event.transferId, event)
        then: "task is scheduled"
            def tasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.RESET_JPY_LAD_UNUSED_FUNDS_TRACKING.name(), null, 1)
        and: "verify task data"
            noExceptionThrown()
            tasks
            def command = jsonConverter.toObject(tasks[0].getData(), JpyLadUnusedFundsTrackingResetCommand.class)
            command.profileId() == profileId
    }

    @Unroll
    def "[PaymentStateChangedEvent] should not queue ResetJpyLadUnusedFundsTrackingTask when #scenario"() {
        given: "a profile"
            def profileId = 126L
            def bankTransactionId = 98766L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: profileCountry])
        and: "a payment state changed event"
            def event = createPaymentStateChangedEvent(profileId, bankTransactionId, state, currency, BigDecimal.valueOf(100000))
        and: "profile client mock"
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "BSS client returns source"
            when(bssClient.getSource(bankTransactionId)).thenReturn(Optional.ofNullable(source))
        and: "feature flag status"
            when(features.isEnabledForProfile("jpy-lad-unused-funds-tracking-enabled", profileId)).thenReturn(featureFlagEnabled)
        when: "payment state changed event is processed"
            wkpTestService.sendJsonMessage(Topics.PAYMENT_STATE_CHANGED, event.transferId, event)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RESET_JPY_LAD_UNUSED_FUNDS_TRACKING.name(), null, 1)
        then: "no task is scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                          | state        | currency           | profileCountry | source              | featureFlagEnabled
            "payment state is not COMPLETED"  | "REJECTED"   | SiteCurrency.JPY   | Country.JP     | "JPY_ZENGIN_JSON"   | true
            "currency is not JPY"             | "COMPLETED"  | SiteCurrency.USD   | Country.JP     | "JPY_ZENGIN_JSON"   | true
            "profile country is not JP"       | "COMPLETED"  | SiteCurrency.JPY   | Country.US     | "JPY_ZENGIN_JSON"   | true
            "source is not ZENGIN"            | "COMPLETED"  | SiteCurrency.JPY   | Country.JP     | "JPY_SWIFT"         | true
            "source is missing"               | "COMPLETED"  | SiteCurrency.JPY   | Country.JP     | null                | true
            "feature flag is disabled"        | "COMPLETED"  | SiteCurrency.JPY   | Country.JP     | "JPY_ZENGIN_JSON"   | false
    }

    private static PaymentStateChangedEvent createPaymentStateChangedEvent(Long profileId, Long bankTransactionId, String state, SiteCurrency currency, BigDecimal amount) {
        def event = new PaymentStateChangedEvent()
        event.setProfileId(profileId)
        event.setBankTransactionId(bankTransactionId)
        event.setTransferId(bankTransactionId + 1000L)
        event.setState(state)
        event.setPaymentTime(ZonedDateTime.now(ClockHolder.getClock()).toInstant())
        event.setAmount(new Money(amount, currency))
        event.setAccountDetailsId(111L)
        event.setTargetAccountId(222L)
        return event
    }
}
