package com.transferwise.autotransfer.model;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
public class ExcessMoney {
    private ExcessMoneyRefundRule triggeredRule;
    private MoneyValue excessAmount;
    private MoneyValue excessAmountInLimitCurrency;
    private Profile profile;

    public boolean exceedsRemediationThreshold() {
        BigDecimal actualBalance = excessAmountInLimitCurrency.getValue()
            .add(triggeredRule.getTargetBalanceAmountAfterExcessRefund(profile));
        return actualBalance.compareTo(triggeredRule.getRemediationTriggerAmount(profile)) >= 0;
    }
}
