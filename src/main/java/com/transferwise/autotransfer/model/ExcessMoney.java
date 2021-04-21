package com.transferwise.autotransfer.model;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.balance.api.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ExcessMoney {
    private ExcessMoneyRefundRule triggeredRule;
    private MoneyValue excessAmount;
}
