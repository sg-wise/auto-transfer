package com.transferwise.autotransfer.utils

import com.transferwise.fx.payment.SiteCurrency
import ee.tw.rate.core.SimpleRate

class SimpleRateImpl implements SimpleRate {
    private double exchangeRate

    public SimpleRateImpl(double exchangeRate) {
        this.exchangeRate = exchangeRate
    }

    @Override
    SiteCurrency getCcy1() {
        return null
    }

    @Override
    SiteCurrency getCcy2() {
        return null
    }

    @Override
    double getValue() {
        return exchangeRate
    }

    @Override
    long getTime() {
        return 0
    }
}
