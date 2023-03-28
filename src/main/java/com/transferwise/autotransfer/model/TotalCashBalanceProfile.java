package com.transferwise.autotransfer.model;

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Comparator;

@Data
@AllArgsConstructor
public class TotalCashBalanceProfile {
    Profile profile;
    MoneyValue balance;
    ExcessMoneyAccountModel excessMoneyAccountModel;
    boolean isPartner;
}
