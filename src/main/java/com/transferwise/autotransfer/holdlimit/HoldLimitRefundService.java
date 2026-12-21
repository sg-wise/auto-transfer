package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundResult;
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal;
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.command.UpdateWithdrawalCommand;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.TransactionStateValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class HoldLimitRefundService {

    private static final String CHANNEL_NAME = "TRANSFER";

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final TransferClient transferClient;
    private final BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository;

    public HoldLimitRefundResult refund(HoldLimitRefundCommand command) {
        var transfer = transferClient.findById(command.transferIdToRefund())
            .orElseThrow(() -> new IllegalArgumentException("Transfer not found for transferId=" + command.transferIdToRefund()));

        WithdrawalResponse reservation = balanceClient.getBalanceReservation(command.balanceReservationId());
        if (reservation == null || reservation.getAmount() == null) {
            throw new IllegalArgumentException("Balance reservation not found for balanceReservationId=" + command.balanceReservationId());
        }

        UpdateWithdrawalCommand withdrawalCommand = UpdateWithdrawalCommand.builder()
            .amount(reservation.getAmount())
            .channelName(CHANNEL_NAME)
            .channelReferenceId(transfer.getId().toString())
            .state(TransactionStateValue.COMPLETED)
            .skipLimitCheck(true)
            .build();

        recordWithdrawal(reservation, transfer);
        WithdrawalResponse withdrawal = balanceClient.updateWithdrawal(command.profileId(), command.balanceReservationId(), withdrawalCommand);
        if (withdrawal == null) {
            throw new IllegalStateException("Balance withdrawal was not completed for transferId=" + command.transferIdToRefund());
        }

        log.info("[HoldLimitRefundService] Completed withdrawal {} for transferId={} profileId={} balanceReservationId={}",
            withdrawal.getId(), command.transferIdToRefund(), command.profileId(), command.balanceReservationId());
        return new HoldLimitRefundResult(withdrawal.getId());
    }

    private void recordWithdrawal(WithdrawalResponse withdrawalResponse, TransferDto depositTransfer) {
        var existing = balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.getId());
        if (existing.isPresent()) {
            if (existing.get().getDepositTransferId() != depositTransfer.getId()) {
                throw new IllegalStateException("Withdrawal is already linked to another transfer: " + withdrawalResponse.getId());
            }
            return;
        }
        balanceDepositWithdrawalRepository.save(
            BalanceDepositWithdrawal.builder()
                .depositTransferId(depositTransfer.getId())
                .withdrawalTransactionId(withdrawalResponse.getId())
                .build());
    }
}
