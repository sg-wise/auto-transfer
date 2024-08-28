package com.transferwise.autotransfer.api;

import com.wise.balance.interfaces.vo.MoneyValue;
import javax.annotation.Nullable;

public record MoneyHeldLimitDto(@Nullable MoneyValue moneyHeldInCash, MoneyValue limitAmount) {

}
