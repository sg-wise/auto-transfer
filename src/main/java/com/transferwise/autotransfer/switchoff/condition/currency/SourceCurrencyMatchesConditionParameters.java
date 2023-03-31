package com.transferwise.autotransfer.switchoff.condition.currency;

import com.transferwise.switchoff.condition.ConditionParameters;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class SourceCurrencyMatchesConditionParameters implements ConditionParameters {

    private Set<String> sourceCurrencies;

}
