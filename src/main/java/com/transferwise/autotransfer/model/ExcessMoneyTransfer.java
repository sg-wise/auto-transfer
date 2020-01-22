package com.transferwise.autotransfer.model;

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.balance.api.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public class ExcessMoneyTransfer {
    private MoneyValue excessMoney;
    private ExcessMoneyAccountModel excessMoneyAccount;
    private Long recipientId;
}
