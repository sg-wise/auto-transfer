package com.transferwise.autotransfer.transferestimates.service.jpn;

import com.transferwise.fx.payment.SiteCurrency;
import ee.tw.rate.core.RateException;
import ee.tw.rate.core.SimpleRate;
import ee.tw.rate.core.SimpleRateClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1ShadowService {
    private final SimpleRateClient simpleRateClient;

    public static final BigDecimal JPN_TYPE1_ALLOWED_AMOUNT_FOR_ESTIMATES = BigDecimal.valueOf(10_000_000);

    public BigDecimal getSourceAmountForType1TransferInCurrency(SiteCurrency sourceCurrency) {
        try {
            SimpleRate rate = simpleRateClient.getRate(SiteCurrency.JPY, sourceCurrency);
            log.info("[JpnType1ShadowService] Conversion rate from JPY to {} is: {}", sourceCurrency, rate.getValue());
            return JPN_TYPE1_ALLOWED_AMOUNT_FOR_ESTIMATES
                .multiply(BigDecimal.valueOf(rate.getValue()));
        } catch (RateException e) {
            log.error("[JpnType1ShadowService] Unable to fetch conversion rate from JPY to " + sourceCurrency.getAlpha3Code(), e);
            throw new RuntimeException(e);
        }
    }
}
