package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;


import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_CHANNEL_TRANSFER;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.command.CreateWithdrawalCommand;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.TransactionStateValue;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class CreateBalanceReservation {

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;

    public Long reserve(Long profileId, Long depositEventBalanceId, Long depositEventGroupId, SiteCurrency reservationCurrency, BigDecimal reservationAmount, Long reservationIdempotencyId) {
        CreateWithdrawalCommand reservationCommand = buildReservationCommand(profileId, depositEventBalanceId, depositEventGroupId, reservationAmount, reservationCurrency);
        UUID reservationUUID = UUID.nameUUIDFromBytes(("auto-transfer-balance-withdrawal-" + reservationIdempotencyId.toString()).getBytes());
        try {
            return balanceClient.createWithdrawal(profileId, reservationUUID, reservationCommand).getId();
        } catch (Exception e) {
            throw new BalanceReservationFailedException("Failed to create balance reservation:" + e.getMessage() + "for profileId: " + profileId);
        }
    }

    private CreateWithdrawalCommand buildReservationCommand(Long profileId, Long depositEventBalanceId, Long depositEventGroupId, BigDecimal reservationAmount, SiteCurrency reservationCurrency) {
        List<Long> allowedBalanceId = depositEventBalanceId != null ? List.of(depositEventBalanceId) : List.of();
        return CreateWithdrawalCommand.builder()
            .amount(new MoneyValue(reservationAmount, reservationCurrency))
            .state(TransactionStateValue.PENDING) //TODO(rxhea): confirm this
            .channelName(DEPOSIT_CHANNEL_TRANSFER) //TODO(rxhea): confirm this
            .channelReferenceId(profileId.toString()) //TODO(rxhea): confirm this
            .allowedSources(List.of(reservationCurrency))
            .allowedBalanceIds(allowedBalanceId)
            .disallowedSources(List.of())
            .groupId(depositEventGroupId)
            .build();
    }

}
