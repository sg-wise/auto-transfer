package com.transferwise.autotransfer.model;

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import lombok.AllArgsConstructor;
import lombok.Getter;

@AllArgsConstructor
@Getter
public class ExcessMoneyTransfer {
    private ExcessMoney excessMoney;
    private ExcessMoneyAccountModel excessMoneyAccount;
    private Long recipientId;
}
