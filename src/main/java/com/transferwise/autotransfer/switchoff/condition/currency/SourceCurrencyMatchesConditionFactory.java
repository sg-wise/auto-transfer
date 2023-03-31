package com.transferwise.autotransfer.switchoff.condition.currency;

import com.google.common.base.Enums;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.switchoff.condition.Condition;
import com.transferwise.switchoff.condition.ConditionFactory;
import com.transferwise.switchoff.error.ValidationException;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static com.transferwise.switchoff.condition.ConditionFactoryValidationUtil.validateEntriesNeitherNullNorEmpty;
import static com.transferwise.switchoff.condition.ConditionFactoryValidationUtil.validateNeitherNullNorEmpty;

@Component
public class SourceCurrencyMatchesConditionFactory implements ConditionFactory<SourceCurrencyMatchesConditionParameters> {

    private static final String SOURCE_CURRENCY_MATCHES_TYPE =  "SOURCE_CURRENCY_MATCHES";

    @Override
    public String getType() {
        return SOURCE_CURRENCY_MATCHES_TYPE;
    }

    @Override
    public Class<SourceCurrencyMatchesConditionParameters> getTargetClass() {
        return SourceCurrencyMatchesConditionParameters.class;
    }

    @Override
    public void validate(SourceCurrencyMatchesConditionParameters parameters) throws ValidationException {
        validateNeitherNullNorEmpty(parameters.getSourceCurrencies(), "sourceCurrencies");
        validateEntriesNeitherNullNorEmpty(parameters.getSourceCurrencies(), "sourceCurrencies");

        for (String currency : parameters.getSourceCurrencies()) {
            Optional<SiteCurrency> currencyOpt = Enums.getIfPresent(SiteCurrency.class, currency).toJavaUtil();
            if (currencyOpt.isEmpty()) {
                throw new ValidationException("unknown_currency", "Currency '%s' is unknown. Known values are:%s",
                    currency, SiteCurrency.values());
            }
        }
    }

    @Override
    public Condition create(SourceCurrencyMatchesConditionParameters parameters) {
        return new SourceCurrencyMatchesCondition(parameters.getSourceCurrencies());
    }
}
