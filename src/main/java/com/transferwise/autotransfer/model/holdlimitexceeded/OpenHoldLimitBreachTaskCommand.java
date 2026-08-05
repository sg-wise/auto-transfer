package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.service.task.interfaces.Money;
import reactor.util.annotation.NonNull;

public record OpenHoldLimitBreachTaskCommand(@NonNull Long profileId, @NonNull Long balanceReservationId, @NonNull Money launchpadTaskAmount,
                                             Long transferId, MoneyValue limitAmount, MoneyValue excessAmount, String creatorClientId) {
}
