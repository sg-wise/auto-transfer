package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.fx.payment.SiteCurrency;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class HoldLimitExcessMoneyEligibilityService {

    private final GetExcessMoney getExcessMoney;

    public boolean isDepositEligibleForExcessMoneyCheck(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);
        return excessMoney.isPresent() && excessMoney.get().getTriggeredRule().getLimitCurrency() != SiteCurrency.MYR;
    }

    public boolean isDepositEligibleForHoldLimitRemediation(Long profileId, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(profileId, depositCurrency);
        return excessMoney.isPresent() && excessMoney.get().getTriggeredRule().getLimitCurrency() == SiteCurrency.MYR;
    }
}
