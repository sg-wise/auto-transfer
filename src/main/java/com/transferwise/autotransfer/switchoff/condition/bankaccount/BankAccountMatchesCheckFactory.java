package com.transferwise.autotransfer.switchoff.condition.bankaccount;

import com.transferwise.switchoff.condition.ConditionFactory;
import com.transferwise.switchoff.error.ValidationException;
import org.springframework.stereotype.Component;

import java.util.Set;

import static com.transferwise.switchoff.condition.ConditionFactoryValidationUtil.*;


@Component
public class BankAccountMatchesCheckFactory implements ConditionFactory<BankAccountMatchesConditionParameters> {
    public static final String TYPE_NAME ="BANK_ACCOUNT_ID_MATCHES";

    @Override
    public String getType() {
        return TYPE_NAME;
    }

    @Override
    public Class<BankAccountMatchesConditionParameters> getTargetClass() {
        return BankAccountMatchesConditionParameters.class;
    }

    @Override
    public void validate(BankAccountMatchesConditionParameters parameters) throws ValidationException {
        Set<Long> bankAccountIds = parameters.getBankAccountIds();
        validateNeitherNullNorEmpty(bankAccountIds, "bankAccountIds");
        validateEntriesNotNull(bankAccountIds, "bankAccountIds");
    }

    @Override
    public BankAccountMatchesCondition create(BankAccountMatchesConditionParameters parameters) {
        return new BankAccountMatchesCondition(parameters.getBankAccountIds());
    }
}
