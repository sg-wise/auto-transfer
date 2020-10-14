package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.balance.api.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@AllArgsConstructor
@Getter
public class MissingExcessMoneyRecipientException extends RuntimeException {
    Long profileId;
    MoneyValue excessMoney;

    public void print() {
        log.error("Missing excess money recipient for profile with id :{} and excessMoney value: {} {}", profileId,
                excessMoney.getValue(), excessMoney.getCurrency().getCode());
    }
}
