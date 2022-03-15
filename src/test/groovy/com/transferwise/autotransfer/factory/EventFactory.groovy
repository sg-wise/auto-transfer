package com.transferwise.autotransfer.factory

import com.transferwise.balance.api.event.v2.DepositEvent
import com.transferwise.balance.api.vo.BalanceTypeValue
import com.transferwise.balance.api.vo.FeeInformationValue
import com.transferwise.balance.api.vo.LedgerEntryValue
import com.transferwise.balance.api.vo.LedgerTypeValue
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.balance.api.vo.RateValue
import com.transferwise.balance.api.vo.ChannelValue
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.DepositIssueFoundEvent

import java.time.Instant

class EventFactory {

	static DepositEvent aDepositEvent() {
		new DepositEvent(
				stepId: 1,
				transactionId: 1,
				accountId: 2,
				profileId: 3,
				creationTime: Instant.now(),
				channel: aChannelValue(),
				rate: aRateValue(),
				fee: aFeeInformationValue(),
				source: anExternalLedgerEntryValue(),
				target: aBalanceLedgerEntryValue()
		)
	}

	static ChannelValue aChannelValue() {
		new ChannelValue("TRANSFER", "REF")
	}

	static FeeInformationValue aFeeInformationValue() {
		new FeeInformationValue(amount(new BigDecimal(10), SiteCurrency.GBP), amount(new BigDecimal(10), SiteCurrency.USD))
	}

	static LedgerEntryValue anExternalLedgerEntryValue() {
		LedgerEntryValue.external(amount(new BigDecimal(10), SiteCurrency.GBP))
	}

	static RateValue aRateValue() {
		new RateValue(BigDecimal.TEN, Instant.now())
	}

	static LedgerEntryValue aBalanceLedgerEntryValue() {
		LedgerEntryValue.balance(
				amount(new BigDecimal(10), SiteCurrency.GBP),
				1,
				BalanceTypeValue.STANDARD.name(),
				LedgerTypeValue.AVAILABLE.name(),
				amount(new BigDecimal(10), SiteCurrency.GBP)
		)
	}

	static MoneyValue amount(BigDecimal amount, SiteCurrency currency) {
		new MoneyValue(amount, currency)
	}


	static aDepositIssueFoundEventNoOrderManual() {
		return aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.MANUAL)
	}

	static aDepositIssueFoundEventNoOrderAsa() {
		return aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT)
	}

	static aDepositIssueFoundEvent(DepositIssueType depositIssueType, SenderIdentificationMethod senderIdentificationMethod) {
		return new DepositIssueFoundEvent([
				eventId: UUID.randomUUID(),
				eventTimestamp: System.currentTimeMillis(),
				bankTransactionId: 1000,
				currency: "EUR",
				amount: 11111d,
				senderProfileId: 678d,
				issueType: depositIssueType,
				identifiedBy: senderIdentificationMethod
		])
	}
}
