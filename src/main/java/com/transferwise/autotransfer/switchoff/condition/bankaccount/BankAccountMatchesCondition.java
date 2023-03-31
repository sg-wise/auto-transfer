package com.transferwise.autotransfer.switchoff.condition.bankaccount;

import com.transferwise.autotransfer.switchoff.AutoTransferSwitchOffContext;
import com.transferwise.switchoff.condition.Condition;
import com.transferwise.switchoff.condition.DomainContext;
import lombok.Data;
import lombok.RequiredArgsConstructor;

import java.util.Set;

@Data
@RequiredArgsConstructor
public class BankAccountMatchesCondition implements Condition {
    private final Set<Long> bankAccountIds;

    @Override
    public Result check(DomainContext domainContext) {
        AutoTransferSwitchOffContext context = (AutoTransferSwitchOffContext) domainContext;

        if (bankAccountIds.contains(context.getBankAccountId())) {
            return Result.matching();
        }

        return Result.notMatching();
    }
}
