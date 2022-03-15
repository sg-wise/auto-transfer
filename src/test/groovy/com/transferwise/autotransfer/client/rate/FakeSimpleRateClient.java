package com.transferwise.autotransfer.client.rate;

import com.transferwise.fx.payment.SiteCurrency;
import ee.tw.rate.api.HistoricalRatesGroup;
import ee.tw.rate.api.RateException;
import ee.tw.rate.api.RateListener;
import ee.tw.rate.api.SimpleRate;
import ee.tw.rate.api.SimpleRateClient;

import java.util.Collection;

public class FakeSimpleRateClient implements SimpleRateClient {

	@Override
	public SimpleRate getRate(SiteCurrency ccy1, SiteCurrency ccy2) throws RateException {
		return null;
	}

	@Override
	public SimpleRate getRate(SiteCurrency ccy1, SiteCurrency ccy2, long timestamp) throws RateException {
		return null;
	}

	@Override
	public Collection<SimpleRate> getAllRates() throws RateException {
		return null;
	}

	@Override
	public Collection<SimpleRate> getAllRates(long timestamp) throws RateException {
		return null;
	}

	@Override
	public Collection<SimpleRate> getAllRates(HistoricalRatesGroup group, SiteCurrency ccy1, SiteCurrency ccy2, long from, long to) throws RateException {
		return null;
	}

	@Override
	public void addRateListener(RateListener listener) {

	}

	@Override
	public void removeRateListener(RateListener listener) {

	}
}
