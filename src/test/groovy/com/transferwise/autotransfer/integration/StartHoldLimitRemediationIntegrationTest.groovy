package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import org.awaitility.core.ConditionTimeoutException
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.when

class StartHoldLimitRemediationIntegrationTest extends BaseIntegrationSpec {

    def "Verify full pipeline works for StartHoldLimitRemediationCommand when External Account exists"() {
        given:
            def reservationTransactionId = 99L
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            def reservationUUID = UUID.randomUUID()
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationUUID)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(eq(profileId))).thenReturn(TestFixtures.aExcessMoneyRefundAccount(profileId))
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationUUID))
        and:
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
        then:
            thrown(ConditionTimeoutException)
    }

    def "Verify full pipeline works for StartHoldLimitRemediationCommand when External Account does not exists"() {
        given:
            def reservationTransactionId = 99L
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            def reservationUUID = UUID.randomUUID()
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationUUID)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(eq(profileId))).thenReturn(null)
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationUUID))
        then:
            def openLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
            noExceptionThrown()
            def openLaunchpadTaskCommand = jsonConverter.toObject(openLaunchpadTask[0].getData(), OpenLaunchpadTaskCommand.class)
            openLaunchpadTaskCommand.profileId() == profileId
            openLaunchpadTaskCommand.balanceReservationId() == reservationTransactionId
            openLaunchpadTaskCommand.launchpadTaskAmount().getAmount() == amount
            openLaunchpadTaskCommand.launchpadTaskAmount().getCurrency() == currency
            openLaunchpadTaskCommand.transferId() == transferId
    }
}
