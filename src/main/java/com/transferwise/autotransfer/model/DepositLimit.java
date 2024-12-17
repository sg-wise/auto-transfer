package com.transferwise.autotransfer.model;

import com.wise.balance.interfaces.vo.MoneyValue;

import java.util.Optional;

public record DepositLimit(MoneyValue remainingContribution, MoneyValue limitAmount) {

}
