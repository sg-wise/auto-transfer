package com.transferwise.autotransfer.switchoff.condition.bankaccount;

import com.transferwise.switchoff.condition.ConditionParameters;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class BankAccountMatchesConditionParameters implements ConditionParameters {
    private Set<Long> bankAccountIds;
}
