package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.reset
import static org.mockito.Mockito.verify
import static org.mockito.Mockito.when

class StartHoldLimitRemediationIntegrationTest extends BaseIntegrationSpec {

    def setup(){
        reset(createBalanceReservation)
    }

    def "Verify full pipeline works for StartHoldLimitRemediationCommand when External Account exists by scheduling transfer"() {
        given:
            def reservationTransactionId = 99L
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            def reservationIdempotencyId = 66L
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(profileId)).thenReturn(TestFixtures.aExcessMoneyRefundAccount(profileId))
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId))
        then:
            def scheduleTransferTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null, 1)
            def transferCommand = jsonConverter.toObject(scheduleTransferTask[0].getData(), TransferFromBalanceReservationCommand.class)
            transferCommand.profileId() == profileId
            transferCommand.balanceReservationId() == reservationTransactionId
            transferCommand.recipientId()== TestFixtures.TEST_RECIPIENT_ID

            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient).getExcessMoneyAccount(profileId) || true
    }

    def "Verify full pipeline works for StartHoldLimitRemediationCommand when External Account does not exists by opening launchpad task"() {
        given:
            def reservationTransactionId = 99L
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            def reservationIdempotencyId = 66L
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(eq(profileId))).thenReturn(null)
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId))
        then:
            def openLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
            noExceptionThrown()
            def openLaunchpadTaskCommand = jsonConverter.toObject(openLaunchpadTask[0].getData(), OpenLaunchpadTaskCommand.class)
            openLaunchpadTaskCommand.profileId() == profileId
            openLaunchpadTaskCommand.balanceReservationId() == reservationTransactionId
            openLaunchpadTaskCommand.launchpadTaskAmount().getAmount() == amount
            openLaunchpadTaskCommand.launchpadTaskAmount().getCurrency() == currency
            openLaunchpadTaskCommand.transferId() == transferId

            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient).getExcessMoneyAccount(profileId) || true
    }
}
