package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import ee.tw.rate.core.SimpleRateClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDefaultDepositLimitService {

    private static final String RECEIVE_ONLY_USD_MAX_LIMIT = "RECEIVE_ONLY_USD_MAX_LIMIT";
    private static final String RECEIVE_ONLY_USD_MIN_LIMIT = "RECEIVE_ONLY_USD_MIN_LIMIT";

    private static final double UPPER_LIMIT_MULTIPLE = 500.0;
    private static final double UPPER_LIMIT_MULTIPLE_HUF = 100000.0;
    private static final double LOWER_LIMIT_MULTIPLE_HUF = 2000.0;
    private static final double LOWER_LIMIT_MULTIPLE = 5.0;
    private static final Set<SiteCurrency> BLACKLISTED_CCY_LIST = Set.of(
        SiteCurrency.INR,
        SiteCurrency.PKR
    );

    // Fallback static values for exceptions when rate can't be fetched.
    private static final Map<SiteCurrency, Double> MAX_AMOUNT_LIMIT_CONFIGURATION = Map.of(
        SiteCurrency.USD, 10000.0,
        SiteCurrency.GBP, 8000.0,
        SiteCurrency.EUR, 9000.0,
        SiteCurrency.AUD, 10000.0,
        SiteCurrency.SGD, 10000.0,
        SiteCurrency.NZD, 10000.0,
        SiteCurrency.CAD, 10000.0,
        SiteCurrency.HUF, 3000000.0
    );

    private static final Map<SiteCurrency, Double> MIN_AMOUNT_LIMIT_CONFIGURATION = Map.of(
        SiteCurrency.USD, 5.0,
        SiteCurrency.GBP, 5.0,
        SiteCurrency.EUR, 5.0,
        SiteCurrency.AUD, 10.0,
        SiteCurrency.SGD, 10.0,
        SiteCurrency.NZD, 10.0,
        SiteCurrency.CAD, 10.0,
        SiteCurrency.HUF, 2000.0
    );

    private final SimpleRateClient rateClient;
    private final ISystemOptionService systemOptionService;

    public Optional<Double> getMaxAmountLimit(SiteCurrency currency) {
        if (BLACKLISTED_CCY_LIST.contains(currency)) {
            throw new IllegalArgumentException(String.format("Blacklisted currency: %s in payment request", currency.name()));
        }
        try {
            double supportedUsdMaxAmount = systemOptionService.getDoubleValue(RECEIVE_ONLY_USD_MAX_LIMIT, 10000.0);
            double rateFromRequestedCurrency = rateClient.getRate(currency, SiteCurrency.USD).getValue();
            double maxAmountLimitForCcy = Math.floor(supportedUsdMaxAmount / rateFromRequestedCurrency);
            if (currency == SiteCurrency.HUF) {
                return Optional.of(roundDownLimit(maxAmountLimitForCcy, UPPER_LIMIT_MULTIPLE_HUF));
            }
            return Optional.of(roundDownLimit(maxAmountLimitForCcy, UPPER_LIMIT_MULTIPLE));
        } catch (Exception ex) {
            log.info("Error occurred in getting the max amount limit for currency: {}, error: {}", currency, ex.getMessage(), ex);
            // return static value
            if (currency == SiteCurrency.HUF) {
                return Optional.of(roundDownLimit(MAX_AMOUNT_LIMIT_CONFIGURATION.get(currency), UPPER_LIMIT_MULTIPLE_HUF));
            }

            return Optional.ofNullable(MAX_AMOUNT_LIMIT_CONFIGURATION.get(currency))
                .map(amount -> roundDownLimit(amount, UPPER_LIMIT_MULTIPLE));
        }
    }

    public Optional<Double> getMinAmountLimit(SiteCurrency currency) {
        if (BLACKLISTED_CCY_LIST.contains(currency)) {
            throw new IllegalArgumentException(String.format("Blacklisted currency: %s in payment request", currency.name()));
        }
        try {
            double supportedUsdMinAmount = systemOptionService.getDoubleValue(RECEIVE_ONLY_USD_MIN_LIMIT, 5.0);
            double rateFromRequestedCurrency = rateClient.getRate(currency, SiteCurrency.USD).getValue();
            double minAmountLimitForCcy = Math.ceil(supportedUsdMinAmount / rateFromRequestedCurrency);
            if (currency == SiteCurrency.HUF) {
                return Optional.of(roundUpLimit(minAmountLimitForCcy, LOWER_LIMIT_MULTIPLE_HUF));
            }
            return Optional.of(roundUpLimit(minAmountLimitForCcy, LOWER_LIMIT_MULTIPLE));
        } catch (Exception ex) {
            log.info("Error occurred in getting the min amount limit for currency: {}, error: {}", currency, ex.getMessage(), ex);
            // return static value
            if (currency == SiteCurrency.HUF) {
                return Optional.of(roundDownLimit(MIN_AMOUNT_LIMIT_CONFIGURATION.get(currency), LOWER_LIMIT_MULTIPLE_HUF));
            }

            return Optional.ofNullable(MIN_AMOUNT_LIMIT_CONFIGURATION.get(currency))
                .map(amount -> roundUpLimit(amount, LOWER_LIMIT_MULTIPLE));
        }
    }

    private double roundDownLimit(double amount, double multiple) {
        return Math.floor(amount / multiple) * multiple;
    }

    private double roundUpLimit(double amount, double multiple) {
        return Math.ceil(amount / multiple) * multiple;
    }

}
