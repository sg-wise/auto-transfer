package com.transferwise.autotransfer.factory

import com.transferwise.account.interfaces.v2.Account
import com.transferwise.account.interfaces.v2.Name
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue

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

	static aAccountResponseWithoutBalances() {
		return new AccountResponse([
				id: 112233L,
				profileId: TEST_PROFILE_ID,
				active: true,
				eligible : true,
				recipientId: TEST_RECIPIENT_ID,
				balances : []
		])
	}

	static aBalanceWithBankDetailsValue(SiteCurrency currency = SiteCurrency.EUR) {
		return new BalanceWithBankDetailsValue([
			currency: currency,
			amount: new MoneyValue(new BigDecimal(0), currency),
			reservedAmount: new MoneyValue(new BigDecimal(0), currency),
			visible: true,
			creationTime: ZonedDateTime.now(),
			modificationTime: ZonedDateTime.now(),
			bankDetails: []
		])
	}

    static anAccount(Long profileId, SiteCurrency currency) {
        new Account([
            creatorId      : 1L,
            profileId      : profileId,
            name           : new Name([fullName: "flying lotus"]),
            currency       : currency.getAlpha3Code(),
            type           : "IndianLocal",
            legalEntityType: "PERSON",
            ownedByCustomer: true,
            details        : [accountNumber: "1111111111", ifscCode: "HDFC0000001"]
        ])
    }
}
