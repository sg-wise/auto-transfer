package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.ninjas.NinjasClient
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent
import com.transferwise.bankdetails.payment.api.event.Topics
import com.transferwise.bankdetails.payment.api.vo.Money
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.fx.payment.SiteCurrency

import java.time.ZonedDateTime

import static org.mockito.ArgumentMatchers.anyBoolean
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.anyString
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static org.mockito.Mockito.when

class BankDetailPaymentRejectedPipelineIntTest extends BaseIntegrationSpec {

    def setup() {
        testTaskHelper.makeDelayedTasksInstant()
    }

    def "Verify full pipeline for a payment rejected event for philippines limit breach" () {
        given:
            Long transactionId  = 5678L
            String reason = "PH_MCA_DEPOSIT_LIMIT_EXCEEDED"
            def event = aEvent(transactionId, "REJECTED", reason)
        and:
            when(ninjasClient.addBankTransactionTag(transactionId, reason.toLowerCase()))
                    .thenReturn(Optional.of(NinjasClient.AddBankTransactionTagResponse.builder().success(true).build()))
        and: "wkp migration is enabled"
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED), anyBoolean())
        when:
            wkpTestService.sendJsonMessage(Topics.PAYMENT_STATE_CHANGED, event.transferId, event)
        and: "bank details payment reject task enques"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name(), null, 10)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        and: "bank details payment reject task finishes"
            testTaskHelper.waitForTaskToFinish(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        and: "tag is added to bank transaction"
            verify(ninjasClient).addBankTransactionTag(transactionId, reason.toLowerCase())
        then:
            noExceptionThrown()
    }

    def "Verify full pipeline for a payment rejected event for other rejection reason" () {
        given:
            Long transactionId  = 5678L
            String reason = "ACCOUNT_INACTIVE"
            def event = aEvent(transactionId, "REJECTED", reason)
        when:
            wkpTestService.sendJsonMessage(Topics.PAYMENT_STATE_CHANGED, event.transferId, event)
        and: "bank details payment reject task enques"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name(), null, 10)
        and: "bank details payment reject task finishes"
            testTaskHelper.waitForTaskToFinish(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name(), null, 10)
        and: "tag is not added to bank transaction"
            verify(ninjasClient, times(0)).addBankTransactionTag(anyLong(), anyString())
        then:
            noExceptionThrown()
    }

    PaymentStateChangedEvent aEvent(Long transactionId, String state, String reason) {
        def event = new PaymentStateChangedEvent()
        event.setProfileId(1234L)
        event.setBankTransactionId(transactionId)
        event.setState(state)
        event.setReason(reason)
        event.setPaymentTime(ZonedDateTime.now(ClockHolder.getClock()).toInstant())
        event.setAmount(new Money(BigDecimal.valueOf(1111D), SiteCurrency.EUR))
        return event;
    }
}
