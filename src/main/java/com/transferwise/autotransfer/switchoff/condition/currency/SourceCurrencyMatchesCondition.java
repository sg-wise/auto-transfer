package com.transferwise.autotransfer.switchoff.condition.currency;

import com.transferwise.autotransfer.switchoff.AutoTransferSwitchOffContext;
import com.transferwise.switchoff.condition.Condition;
import com.transferwise.switchoff.condition.DomainContext;
import lombok.Data;
import lombok.RequiredArgsConstructor;

import java.util.Set;

@Data
@RequiredArgsConstructor
public class SourceCurrencyMatchesCondition implements Condition {
    private final Set<String> currencyIso3Codes;

    @Override
    public Result check(DomainContext context) {
        AutoTransferSwitchOffContext autoTransferSwitchOffContext = (AutoTransferSwitchOffContext) context;

        if (autoTransferSwitchOffContext.getSourceCurrency() == null) {
            return Result.notMatching();
        }

        if (currencyIso3Codes.contains(autoTransferSwitchOffContext.getSourceCurrency().getAlpha3Code())) {
            return Result.matching();
        }

        return Result.notMatching();
    }
}
