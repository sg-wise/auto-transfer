package com.transferwise.autotransfer.factory

import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.fx.payment.SiteCurrency

import java.time.ZonedDateTime

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_PROFILE_ID
import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_RECIPIENT_ID

class AccountFactory {

	static aAccountResponse() {
		return new AccountResponse([
			id: 112233L,
			profileId: TEST_PROFILE_ID,
			active: true,
			eligible : true,
			recipientId: TEST_RECIPIENT_ID,
			balances : Arrays.asList(aBalanceWithBankDetailsValue())
		])
	}

	static aBalanceWithBankDetailsValue() {
		return new BalanceWithBankDetailsValue([
			currency: SiteCurrency.EUR,
			amount: new MoneyValue(new BigDecimal(0), SiteCurrency.EUR),
			reservedAmount: new MoneyValue(new BigDecimal(0), SiteCurrency.EUR),
			visible: true,
			creationTime: ZonedDateTime.now(),
			modificationTime: ZonedDateTime.now(),
			bankDetails: []
		])
	}
}
