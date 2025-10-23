package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenLaunchpadTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency

import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.*

class StartHoldLimitRemediationIntegrationTest extends BaseIntegrationSpec {

    def setup() {
        reset(createBalanceReservation)
        reset(profileClient)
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
            def excessAccount = TestFixtures.aExcessMoneyRefundAccount(profileId)
            def excessAccountRecipient = AccountFactory.anAccount(profileId, SiteCurrency.MYR)
            String reservationIdempotencyId = "abcd"
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(profileId)).thenReturn(TestFixtures.aExcessMoneyRefundAccount(profileId))
            when(profileClient.getProfileById(profileId)).thenReturn(ProfileFactory.aProfileWithProperties(profileId: profileId, country: Country.MY))
            when(accountDetailsClient.getAccount(excessAccount.getRecipientId())).thenReturn(excessAccountRecipient)
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId, false))
        then:
            def scheduleTransferTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null, 1)
            def transferCommand = jsonConverter.toObject(scheduleTransferTask[0].getData(), TransferFromBalanceReservationCommand.class)
            transferCommand.profileId() == profileId
            transferCommand.balanceReservationId() == reservationTransactionId
            transferCommand.recipientId() == TestFixtures.TEST_RECIPIENT_ID

            scheduleTransferTask[0].getId().toString() == UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "transfer-from-balance-reservation-" + profileId + "-" + TestFixtures.TEST_RECIPIENT_ID + "-" + reservationTransactionId).getBytes()).toString()

            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient).getExcessMoneyAccount(profileId) || true
            verify(accountDetailsClient).getAccount(excessAccount.getRecipientId()) || true
            verify(profileClient).getProfileById(profileId) || true
            verify(asiaGatewayClient, never()).deleteExcessMoneyAccount(profileId) || true
    }

    def "Verify full pipeline works for StartHoldLimitRemediationCommand when External Account is not valid by deleting EA and opening launchpad task"() {
        given:
            def reservationTransactionId = 99L
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            String reservationIdempotencyId = "abcd"
            def excessAccount = TestFixtures.aExcessMoneyRefundAccount(profileId)
            def excessAccountRecipient = AccountFactory.anAccount(profileId, SiteCurrency.SGD)
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(profileId)).thenReturn(excessAccount)
            when(profileClient.getProfileById(profileId)).thenReturn(ProfileFactory.aProfileWithProperties(profileId: profileId, country: Country.MY))
            when(accountDetailsClient.getAccount(excessAccount.getRecipientId())).thenReturn(excessAccountRecipient)
            doNothing().when(asiaGatewayClient).deleteExcessMoneyAccount(profileId)
            doNothing().when(notificationServiceClient).sendNotification(any())
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId, false))
        then:
            def openLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
            noExceptionThrown()
            def openLaunchpadTaskCommand = jsonConverter.toObject(openLaunchpadTask[0].getData(), OpenLaunchpadTaskCommand.class)
            openLaunchpadTaskCommand.profileId() == profileId
            openLaunchpadTaskCommand.balanceReservationId() == reservationTransactionId
            openLaunchpadTaskCommand.launchpadTaskAmount().getAmount() == amount
            openLaunchpadTaskCommand.launchpadTaskAmount().getCurrency() == currency
            openLaunchpadTaskCommand.transferId() == transferId

            openLaunchpadTask[0].getId().toString() == UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "open-launchpad-task-" + profileId + "-" + reservationTransactionId).getBytes()).toString()

            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient).getExcessMoneyAccount(profileId) || true
            verify(accountDetailsClient, times(2)).getAccount(excessAccount.getRecipientId()) || true
            verify(profileClient, times(2)).getProfileById(profileId) || true
            verify(asiaGatewayClient).deleteExcessMoneyAccount(profileId) || true
            verify(notificationServiceClient).sendNotification(argThat { it ->
                it.notificationId == "myr-limit-external-account-deleted"
            })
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
            String reservationIdempotencyId = "abcd"
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(eq(profileId))).thenReturn(null)
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId, false))
        then:
            def openLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
            noExceptionThrown()
            def openLaunchpadTaskCommand = jsonConverter.toObject(openLaunchpadTask[0].getData(), OpenLaunchpadTaskCommand.class)
            openLaunchpadTaskCommand.profileId() == profileId
            openLaunchpadTaskCommand.balanceReservationId() == reservationTransactionId
            openLaunchpadTaskCommand.launchpadTaskAmount().getAmount() == amount
            openLaunchpadTaskCommand.launchpadTaskAmount().getCurrency() == currency
            openLaunchpadTaskCommand.transferId() == transferId

            openLaunchpadTask[0].getId().toString() == UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "open-launchpad-task-" + profileId + "-" + reservationTransactionId).getBytes()).toString()

            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient).getExcessMoneyAccount(profileId) || true
    }

    def "Verify full pipeline works for StartHoldLimitRemediationCommand when disableAutoTransfer is true by opening launchpad task"() {
        given:
            def reservationTransactionId = 99L
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            String reservationIdempotencyId = "abcd"
        and:
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId, true))
        then:
            def openLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
            noExceptionThrown()
            def openLaunchpadTaskCommand = jsonConverter.toObject(openLaunchpadTask[0].getData(), OpenLaunchpadTaskCommand.class)
            openLaunchpadTaskCommand.profileId() == profileId
            openLaunchpadTaskCommand.balanceReservationId() == reservationTransactionId
            openLaunchpadTaskCommand.launchpadTaskAmount().getAmount() == amount
            openLaunchpadTaskCommand.launchpadTaskAmount().getCurrency() == currency
            openLaunchpadTaskCommand.transferId() == transferId

            openLaunchpadTask[0].getId().toString() == UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "open-launchpad-task-" + profileId + "-" + reservationTransactionId).getBytes()).toString()

            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient, never()).getExcessMoneyAccount(profileId) || true
            verify(accountDetailsClient, never()).getAccount(anyLong()) || true
            verify(profileClient, never()).getProfileById(profileId) || true
            verify(asiaGatewayClient, never()).deleteExcessMoneyAccount(profileId) || true
            verify(notificationServiceClient, never()).sendNotification(any()) || true
    }
}
