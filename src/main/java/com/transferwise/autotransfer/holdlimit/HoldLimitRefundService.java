package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundCommand;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitRefundResult;
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal;
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.TransactionStateValue;
import java.util.List;
import java.util.UUID;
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

    public HoldLimitRefundResult refund(HoldLimitRefundCommand command, UUID idempotenceId) {
        var transfer = transferClient.findById(command.transferIdToRefund())
            .orElseThrow(() -> new IllegalArgumentException("Transfer not found for transferId=" + command.transferIdToRefund()));

        WithdrawalResponse reservation = balanceClient.getBalanceReservation(command.balanceReservationId());
        if (reservation == null || reservation.getAmount() == null) {
            throw new IllegalArgumentException("Balance reservation not found for balanceReservationId=" + command.balanceReservationId());
        }

        CreateWithdrawalCommand withdrawalCommand = CreateWithdrawalCommand.builder()
            .amount(reservation.getAmount())
            .allowedSources(List.of(reservation.getAmount().getCurrency()))
            .channelName(CHANNEL_NAME)
            .channelReferenceId(transfer.getId().toString())
            .state(TransactionStateValue.COMPLETED)
            .skipLimitCheck(true)
            .build();

        WithdrawalResponse withdrawal = balanceClient.createWithdrawal(command.profileId(), idempotenceId, withdrawalCommand);
        if (withdrawal == null) {
            throw new IllegalStateException("Balance withdrawal was not created for transferId=" + command.transferIdToRefund());
        }

        recordWithdrawal(withdrawal, transfer);

        log.info("[HoldLimitRefundService] Created withdrawal {} for transferId={} profileId={} balanceReservationId={}",
            withdrawal.getId(), command.transferIdToRefund(), command.profileId(), command.balanceReservationId());
        return new HoldLimitRefundResult(withdrawal.getId());
    }

    private void recordWithdrawal(WithdrawalResponse withdrawalResponse, TransferDto depositTransfer) {
        balanceDepositWithdrawalRepository.save(
            BalanceDepositWithdrawal.builder()
                .depositTransferId(depositTransfer.getId())
                .withdrawalTransactionId(withdrawalResponse.getId())
                .build());
    }
}
