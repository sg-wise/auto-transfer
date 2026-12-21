package com.transferwise.autotransfer.holdlimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.transfer.api.entity.TransferDto
import com.wise.balance.interfaces.command.UpdateWithdrawalCommand
import com.wise.balance.interfaces.vo.TransactionStateValue
import spock.lang.Specification

class HoldLimitRefundServiceSpec extends Specification {

    BalanceClient balanceClient = Mock()
    TransferClient transferClient = Mock()
    BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository = Mock()
    HoldLimitRefundService service

    def setup() {
        service = new HoldLimitRefundService(balanceClient, transferClient, balanceDepositWithdrawalRepository)
    }

    def "refund completes the existing reservation and records its transfer mapping first"() {
        given:
            def profileId = 123L
            def transferId = 456L
            def reservationId = 789L
            def amount = BigDecimal.valueOf(500)
            def command = new HoldLimitRefundCommand(profileId, transferId, reservationId)
            def transfer = new TransferDto(id: transferId)
            def reservation = BalanceTestFactory.aWithdrawalResponse(amount, SiteCurrency.INR, reservationId)

        when:
            def result = service.refund(command)

        then:
            1 * transferClient.findById(transferId) >> Optional.of(transfer)
            1 * balanceClient.getBalanceReservation(reservationId) >> reservation
            1 * balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(reservationId) >> Optional.empty()
            1 * balanceDepositWithdrawalRepository.save({ BalanceDepositWithdrawal balanceDepositWithdrawal ->
                balanceDepositWithdrawal.depositTransferId == transferId &&
                    balanceDepositWithdrawal.withdrawalTransactionId == reservationId
            })
        then:
            1 * balanceClient.updateWithdrawal(profileId, reservationId, { UpdateWithdrawalCommand withdrawalCommand ->
                withdrawalCommand.amount.value == amount &&
                    withdrawalCommand.amount.currency == SiteCurrency.INR &&
                    withdrawalCommand.state == TransactionStateValue.COMPLETED &&
                    withdrawalCommand.channelName == "TRANSFER" &&
                    withdrawalCommand.channelReferenceId == transferId.toString() &&
                    withdrawalCommand.limitCheckSkipped
            }) >> reservation
            result.withdrawalTransactionId() == reservationId
    }

    def "refund fails before withdrawal when transfer is missing"() {
        given:
            def command = new HoldLimitRefundCommand(123L, 456L, 789L)

        when:
            service.refund(command)

        then:
            1 * transferClient.findById(456L) >> Optional.empty()
            0 * balanceClient.updateWithdrawal(_, _, _)
            0 * balanceDepositWithdrawalRepository.save(_)
            thrown(IllegalArgumentException)
    }

    def "retry reuses the existing mapping and completes the reservation"() {
        given:
            def command = new HoldLimitRefundCommand(123L, 456L, 789L)
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.INR, 789L)
            def mapping = BalanceDepositWithdrawal.builder().depositTransferId(456L).withdrawalTransactionId(789L).build()

        when:
            def result = service.refund(command)

        then:
            1 * transferClient.findById(456L) >> Optional.of(new TransferDto(id: 456L))
            1 * balanceClient.getBalanceReservation(789L) >> reservation
            1 * balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(789L) >> Optional.of(mapping)
            0 * balanceDepositWithdrawalRepository.save(_)
            1 * balanceClient.updateWithdrawal(123L, 789L, _) >> reservation
            result.withdrawalTransactionId() == 789L
    }

    def "refund rejects a reservation already linked to another transfer"() {
        given:
            def command = new HoldLimitRefundCommand(123L, 456L, 789L)
            def reservation = BalanceTestFactory.aWithdrawalResponse(BigDecimal.TEN, SiteCurrency.INR, 789L)
            def mapping = BalanceDepositWithdrawal.builder().depositTransferId(999L).withdrawalTransactionId(789L).build()

        when:
            service.refund(command)

        then:
            1 * transferClient.findById(456L) >> Optional.of(new TransferDto(id: 456L))
            1 * balanceClient.getBalanceReservation(789L) >> reservation
            1 * balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(789L) >> Optional.of(mapping)
            0 * balanceClient.updateWithdrawal(_, _, _)
            thrown(IllegalStateException)
    }
}
