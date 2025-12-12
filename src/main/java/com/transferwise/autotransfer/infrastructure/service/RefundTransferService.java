package com.transferwise.autotransfer.infrastructure.service;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_CHANNEL_TRANSFER;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal;
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.TransactionStateValue;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class RefundTransferService {

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository;
    private final NinjasClient ninjasClient;

    public void refundDepositTransfer(DepositEvent depositEvent, TransferDto depositTransfer, UUID idempotenceId) {
        log.info("Processing refund for deposit={} for profile={}",
            depositEvent.getStepId(), depositEvent.getProfileId());

        var withdrawalResponse = withdrawFromBalanceAndRefundDeposit(depositTransfer, depositEvent.getProfileId(), idempotenceId);
        persistWithdrawal(withdrawalResponse, depositTransfer);

        log.info("Created withdrawal with id={} for cancellation deposit={} for profile={}",
            withdrawalResponse.getId(), depositEvent.getStepId(), depositEvent.getProfileId());
    }

    public void addTransferTag(Long transferId, String tagName) {
        try {
            var response = ninjasClient.addTransferTag(transferId, tagName);
            if (response.isEmpty() || Boolean.FALSE.equals(response.get().getSuccess())) {
                log.info("Unable to add tag: {} on transfer: {}", tagName, transferId);
                return;
            }
            log.info("Successfully added tag: {} on transfer: {}", tagName, transferId);
        } catch (Exception e) {
            log.info("Error in adding tag: {} on transfer: {}. Failed with error: {}", tagName, transferId, e.getMessage(), e);
        }
    }

    private WithdrawalResponse withdrawFromBalanceAndRefundDeposit(TransferDto depositTransfer, Long profileId, UUID idempotenceId) {
        var depositTransferId = depositTransfer.getId();
        var depositCurrency = SiteCurrency.findByCode(depositTransfer.getTargetCurrency());
        var depositAmount = depositTransfer.getTargetValue();

        return balanceClient.createWithdrawal(
            profileId,
            idempotenceId,
            CreateWithdrawalCommand.builder()
                .allowedSources(List.of(depositCurrency))
                .amount(new MoneyValue(BigDecimal.valueOf(depositAmount), depositCurrency))
                .channelName(DEPOSIT_CHANNEL_TRANSFER)
                .channelReferenceId(depositTransferId.toString())
                .state(TransactionStateValue.COMPLETED)
                .build());
    }

    private void persistWithdrawal(WithdrawalResponse withdrawalResponse, TransferDto depositTransfer) {
        balanceDepositWithdrawalRepository.save(
            BalanceDepositWithdrawal.builder()
                .depositTransferId(depositTransfer.getId())
                .withdrawalTransactionId(withdrawalResponse.getId())
                .build());
    }

}
