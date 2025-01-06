package com.transferwise.autotransfer.infrastructure.service.common;

import com.transferwise.fx.payment.SiteCurrency;
import ee.tw.rate.core.SimpleRateClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class RateService {

    private final SimpleRateClient rateClient;

    public BigDecimal getRate(SiteCurrency fromCcy, SiteCurrency toCcy) {
        try {
            if (fromCcy.equals(toCcy)) {
                return BigDecimal.ONE;
            }
            return BigDecimal.valueOf(rateClient.getRate(fromCcy, toCcy).getValue());
        } catch (Exception ex) {
            throw new RuntimeException("Error fetching rate", ex);
        }
    }
}
