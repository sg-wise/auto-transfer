package com.transferwise.autotransfer.client.rate;

import com.google.common.collect.Maps;
import com.transferwise.fx.payment.SiteCurrency;
import ee.tw.rate.core.HistoricalRatesGroup;
import ee.tw.rate.core.RateListener;
import ee.tw.rate.core.SimpleRate;
import ee.tw.rate.core.SimpleRateClient;
import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;

import java.util.Collection;
import java.util.Map;

public class FakeSimpleRateClient implements SimpleRateClient {

    private Map<CurrencyPair, SimpleRate> rates;

    public FakeSimpleRateClient() {
        this.cleanup();
    }

    public void cleanup() {
        rates = Maps.newHashMap();
    }

    public void addRate(SiteCurrency ccy1, SiteCurrency ccy2, double rate) {
        rates.put(new CurrencyPair(ccy1, ccy2), new MockRate(rate));
        rates.put(new CurrencyPair(ccy2, ccy1), new MockRate((1.0 / rate)));
    }

    @Override
    public SimpleRate getRate(SiteCurrency ccy1, SiteCurrency ccy2) {
        return rates.getOrDefault(new CurrencyPair(ccy1, ccy2), new MockRate(1));
    }

    @Override
    public SimpleRate getRate(SiteCurrency ccy1, SiteCurrency ccy2, long timestamp) {
        return getRate(ccy1, ccy2);
    }

    @Override
    public Collection<SimpleRate> getAllRates() {
        return null;
    }

    @Override
    public Collection<SimpleRate> getAllRates(long l) {
        return null;
    }

    @Override
    public Collection<SimpleRate> getAllRates(HistoricalRatesGroup historicalRatesGroup, SiteCurrency siteCurrency, SiteCurrency siteCurrency1, long l, long l1) {
        return null;
    }

    @Override
    public void addRateListener(RateListener listener) {
    }

    @Override
    public void removeRateListener(RateListener listener) {
    }

    public static class MockRate implements SimpleRate {

        private SiteCurrency ccy1;
        private SiteCurrency ccy2;
        private double rate;

        public MockRate(double rate) {
            this.ccy1 = SiteCurrency.USD;
            this.ccy2 = SiteCurrency.USD;
            this.rate = rate;
        }

        public MockRate(SiteCurrency ccy1, SiteCurrency ccy2, double rate) {
            this.ccy1 = ccy1;
            this.ccy2 = ccy2;
            this.rate = rate;
        }

        @Override
        public SiteCurrency getCcy1() {
            return ccy1;
        }

        @Override
        public SiteCurrency getCcy2() {
            return ccy2;
        }

        @Override
        public double getValue() {
            return rate;
        }

        @Override
        public long getTime() {
            return System.currentTimeMillis();
        }
    }

    @EqualsAndHashCode
    @RequiredArgsConstructor
    private static class CurrencyPair {
        private final SiteCurrency ccy1;
        private final SiteCurrency ccy2;
    }
}
