package com.transferwise.autotransfer.integration.holdlimitexceeded

import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.OpenHoldLimitBreachTaskCommand
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import org.awaitility.core.ConditionTimeoutException

import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.*

class StartHoldLimitRemediationIntegrationTest extends BaseIntegrationSpec {

    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def setup() {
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
            def excessAccount = TestFixtures.aExcessMoneyRefundAccount(profileId)
            def excessAccountRecipient = AccountFactory.anAccount(profileId, SiteCurrency.MYR)
            String reservationIdempotencyId = "abcd"
        and:
            when(balanceClient.getProfileBalances(profileId, BALANCE_QUERY)).thenReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR)))
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(profileId)).thenReturn(TestFixtures.aExcessMoneyRefundAccount(profileId))
            when(profileClient.getProfileById(profileId)).thenReturn(ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY))
            when(accountDetailsClient.getAccount(excessAccount.getRecipientId())).thenReturn(excessAccountRecipient)
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId))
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
            verify(profileClient, times(2)).getProfileById(profileId) || true
            verify(asiaGatewayClient, never()).deleteExcessMoneyAccount(profileId) || true
            verify(balanceClient).getProfileBalances(profileId, BALANCE_QUERY) || true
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
            when(balanceClient.getProfileBalances(profileId, BALANCE_QUERY)).thenReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR)))
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(profileId)).thenReturn(excessAccount)
            when(profileClient.getProfileById(profileId)).thenReturn(ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY))
            when(accountDetailsClient.getAccount(excessAccount.getRecipientId())).thenReturn(excessAccountRecipient)
            doNothing().when(asiaGatewayClient).deleteExcessMoneyAccount(profileId)
            doNothing().when(notificationServiceClient).sendNotification(any())
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId))
        then:
            def openHoldLimitBreachTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
            noExceptionThrown()
            def openHoldLimitBreachTaskCommand = jsonConverter.toObject(openHoldLimitBreachTask[0].getData(), OpenHoldLimitBreachTaskCommand.class)
            openHoldLimitBreachTaskCommand.profileId() == profileId
            openHoldLimitBreachTaskCommand.balanceReservationId() == reservationTransactionId
            openHoldLimitBreachTaskCommand.launchpadTaskAmount().getAmount() == amount
            openHoldLimitBreachTaskCommand.launchpadTaskAmount().getCurrency() == currency
            openHoldLimitBreachTaskCommand.transferId() == transferId
            openHoldLimitBreachTaskCommand.limitAmount() != null
            openHoldLimitBreachTaskCommand.excessAmount() != null

            openHoldLimitBreachTask[0].getId().toString() == UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "open-launchpad-task-" + profileId + "-" + reservationTransactionId).getBytes()).toString()

            verify(balanceClient).getProfileBalances(profileId, BALANCE_QUERY) || true
            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient).getExcessMoneyAccount(profileId) || true
            verify(accountDetailsClient, times(2)).getAccount(excessAccount.getRecipientId()) || true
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
            when(balanceClient.getProfileBalances(profileId, BALANCE_QUERY)).thenReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000L), SiteCurrency.MYR)))
            when(profileClient.getProfileById(profileId)).thenReturn(ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY))
            when(createBalanceReservation.reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId)).thenReturn(reservationTransactionId)
            when(asiaGatewayClient.getExcessMoneyAccount(eq(profileId))).thenReturn(null)
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId))
        then:
            def openHoldLimitBreachTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
            noExceptionThrown()
            def openHoldLimitBreachTaskCommand = jsonConverter.toObject(openHoldLimitBreachTask[0].getData(), OpenHoldLimitBreachTaskCommand.class)
            openHoldLimitBreachTaskCommand.profileId() == profileId
            openHoldLimitBreachTaskCommand.balanceReservationId() == reservationTransactionId
            openHoldLimitBreachTaskCommand.launchpadTaskAmount().getAmount() == amount
            openHoldLimitBreachTaskCommand.launchpadTaskAmount().getCurrency() == currency
            openHoldLimitBreachTaskCommand.transferId() == transferId
            openHoldLimitBreachTaskCommand.limitAmount() != null
            openHoldLimitBreachTaskCommand.excessAmount() != null

            openHoldLimitBreachTask[0].getId().toString() == UUID.nameUUIDFromBytes(("start-hold-limit-remediation-" + "open-launchpad-task-" + profileId + "-" + reservationTransactionId).getBytes()).toString()

            verify(balanceClient).getProfileBalances(profileId, BALANCE_QUERY) || true
            verify(createBalanceReservation).reserve(profileId, balanceId, groupId, currency, amount, reservationIdempotencyId) || true
            verify(asiaGatewayClient).getExcessMoneyAccount(profileId) || true
    }

    def "Verify full pipeline works for StartHoldLimitRemediationCommand when excess money is no longer there"() {
        given:
            def profileId = 10L
            def amount = BigDecimal.TEN
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            String reservationIdempotencyId = "abcd"
        and:
            when(profileClient.getProfileById(profileId)).thenReturn(ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY))
            when(balanceClient.getProfileBalances(profileId, BALANCE_QUERY)).thenReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000L), SiteCurrency.MYR)))
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId))
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
        then:
            thrown(ConditionTimeoutException)
            verify(balanceClient).getProfileBalances(profileId, BALANCE_QUERY) || true
    }

    def "Verify pipeline skips remediation when balance exceeds limit but is below remediation trigger threshold"() {
        given:
            def profileId = 10L
            def amount = new BigDecimal("100.99")
            def currency = SiteCurrency.MYR
            def transferId = 5L
            def balanceId = 88L
            def groupId = 77L
            String reservationIdempotencyId = "abcd"
        and: "balance is 20,000.99 MYR — above 20,000 limit but below 20,001 remediation trigger"
            when(profileClient.getProfileById(profileId)).thenReturn(ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY))
            when(balanceClient.getProfileBalances(profileId, BALANCE_QUERY)).thenReturn(List.of(BalanceHelper.makeBalanceValue(new BigDecimal("20000.99"), SiteCurrency.MYR)))
        when:
            startHoldLimitRemediation.execute(new StartHoldLimitRemediationCommand(profileId, amount, currency, transferId, balanceId, groupId, reservationIdempotencyId))
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.OPEN_LAUNCHPAD_TASK.name(), null, 1)
        then:
            thrown(ConditionTimeoutException)
            verify(createBalanceReservation, never()).reserve(eq(profileId), eq(balanceId), eq(groupId), eq(currency), eq(amount), eq(reservationIdempotencyId)) || true
            verify(balanceClient).getProfileBalances(profileId, BALANCE_QUERY) || true
    }
}
