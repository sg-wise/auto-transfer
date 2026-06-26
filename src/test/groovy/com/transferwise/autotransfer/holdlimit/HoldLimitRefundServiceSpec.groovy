package com.transferwise.autotransfer.holdlimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.transfer.api.entity.TransferDto
import com.wise.balance.interfaces.command.CreateWithdrawalCommand
import spock.lang.Specification

class HoldLimitRefundServiceSpec extends Specification {

    BalanceClient balanceClient = Mock()
    TransferClient transferClient = Mock()
    BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository = Mock()
    HoldLimitRefundService service

    def setup() {
        service = new HoldLimitRefundService(balanceClient, transferClient, balanceDepositWithdrawalRepository)
    }

    def "refund creates withdrawal from reservation amount and records shared withdrawal mapping"() {
        given:
            def profileId = 123L
            def transferId = 456L
            def reservationId = 789L
            def withdrawalId = 987L
            def taskId = UUID.randomUUID()
            def amount = BigDecimal.valueOf(500)
            def command = new HoldLimitRefundCommand(profileId, transferId, reservationId)
            def transfer = new TransferDto(id: transferId)
            def reservation = BalanceTestFactory.aWithdrawalResponse(amount, SiteCurrency.INR, reservationId)
            def withdrawal = BalanceTestFactory.aWithdrawalResponse(amount, SiteCurrency.INR, withdrawalId)

        when:
            def result = service.refund(command, taskId)

        then:
            1 * transferClient.findById(transferId) >> Optional.of(transfer)
            1 * balanceClient.getBalanceReservation(reservationId) >> reservation
            1 * balanceClient.createWithdrawal(profileId, taskId, { CreateWithdrawalCommand withdrawalCommand ->
                withdrawalCommand.getAmount().get().value == amount &&
                    withdrawalCommand.getAmount().get().currency == SiteCurrency.INR &&
                    withdrawalCommand.allowedSources == [SiteCurrency.INR] &&
                    withdrawalCommand.channelName == "TRANSFER" &&
                    withdrawalCommand.channelReferenceId == transferId.toString() &&
                    withdrawalCommand.limitCheckSkipped
            }) >> withdrawal
            1 * balanceDepositWithdrawalRepository.save({ BalanceDepositWithdrawal balanceDepositWithdrawal ->
                balanceDepositWithdrawal.depositTransferId == transferId &&
                    balanceDepositWithdrawal.withdrawalTransactionId == withdrawalId
            })
            result.withdrawalTransactionId() == withdrawalId
    }

    def "refund fails before withdrawal when transfer is missing"() {
        given:
            def command = new HoldLimitRefundCommand(123L, 456L, 789L)

        when:
            service.refund(command, UUID.randomUUID())

        then:
            1 * transferClient.findById(456L) >> Optional.empty()
            0 * balanceClient.createWithdrawal(_, _, _)
            0 * balanceDepositWithdrawalRepository.save(_)
            thrown(IllegalArgumentException)
    }
}
