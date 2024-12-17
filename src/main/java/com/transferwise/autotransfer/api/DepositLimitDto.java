package com.transferwise.autotransfer.api;

import com.wise.balance.interfaces.vo.MoneyValue;

public record DepositLimitDto(MoneyValue remainingContributionAmount, MoneyValue limitAmount) {

}
