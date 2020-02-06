package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import ee.tw.rate.api.RateException;
import ee.tw.rate.api.SimpleRateClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ExcessMoneyConditionService {
    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;

    @Autowired
    @Qualifier("cached")
    private BalanceClient balanceClient;

    @Autowired
    private SimpleRateClient rateClient;

    private static final String SINGAPORE_ISO3CODE = "SGP";

    private static final BigDecimal BALANCE_AFTER_EXCESS_MONEY_TRANSFER = BigDecimal.valueOf(5000);
    private static final BigDecimal SINGAPORE_BALANCE_LIMIT = BigDecimal.valueOf(5020);

    public MoneyValue getSingaporeExcessMoney(Long profileId, SiteCurrency depositCurrency) {
        if (!isSingaporePersonalProfile(profileId))
            return new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD);

        return getExcessMoney(profileId, depositCurrency);
    }

    private boolean isSingaporePersonalProfile(Long profileId) {
        try {
            return isSingaporePersonalProfile(profileClient.getProfileById(profileId));
        } catch (Exception exception) {
            log.warn("Failed to retrieve profile id " + profileId + ": " + exception.toString());
            return false;
        }
    }

    public boolean isSingaporePersonalProfile(Profile profile) {
        return profile != null
                && profile.getType() == ProfileType.PERSONAL
                && profile.getAddress() != null
                && SINGAPORE_ISO3CODE.equalsIgnoreCase(profile.getAddress().getCountryIso3Code());
    }

    private MoneyValue getExcessMoney(Long profileId, SiteCurrency depositCurrency) {
        try {
            Optional<AccountResponse> accountResponse = balanceClient.getActiveAccount(profileId);
            if (!accountResponse.isPresent()) {
                log.warn("[EXCESS MONEY] Missing borderless account for profile {}", profileId);
                return new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD);
            }

            List<MoneyValue> balanceList = accountResponse.get().getBalances().stream()
                    .map(balance -> balance.getAmount()).collect(Collectors.toList());
            MoneyValue totalBalance = getTotalBalanceInSgd(balanceList);
            log.info("[EXCESS MONEY] Total SGD balance for profile " + profileId + " is " + totalBalance.getValue().toString());
            if (totalBalance.getValue().compareTo(SINGAPORE_BALANCE_LIMIT) <= 0)
                return new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD);

            BigDecimal sgdExcessMoney = totalBalance.getValue().subtract(BALANCE_AFTER_EXCESS_MONEY_TRANSFER);
            double exchangeRate = rateClient.getRate(SiteCurrency.SGD, depositCurrency).getValue();
            BigDecimal depositCurrencyExcessMoney = sgdExcessMoney.multiply(BigDecimal.valueOf(exchangeRate));
            return new MoneyValue(depositCurrencyExcessMoney, depositCurrency);
        } catch (Exception exception) {
            log.warn("Failed to compute excess money for profile id " + profileId + ": " + exception.toString());
            return new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD);
        }
    }

    private MoneyValue getTotalBalanceInSgd(List<MoneyValue> balanceList) throws RateException {
        BigDecimal totalBalanceInSgd = BigDecimal.ZERO;
        for (MoneyValue balance : balanceList) {
            double exchangeRate = rateClient.getRate(balance.getCurrency(), SiteCurrency.SGD).getValue();
            totalBalanceInSgd = totalBalanceInSgd.add(balance.getValue().multiply(BigDecimal.valueOf(exchangeRate)));
        }
        return new MoneyValue(totalBalanceInSgd, SiteCurrency.SGD);
    }
}
