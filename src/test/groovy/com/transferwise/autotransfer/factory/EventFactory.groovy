package com.transferwise.autotransfer.factory

import com.transferwise.balance.api.event.DepositEvent
import com.transferwise.balance.api.event.WithdrawalEvent
import com.transferwise.balance.api.vo.BalanceTypeValue
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.DepositIssueFoundEvent

import java.time.Instant

class EventFactory {

	static aDepositEvent() {
		return DepositEvent.builder()
				.stepId(1L)
				.transactionId(1L)
				.accountId(1L)
				.profileId(1L)
				.creationTime(Instant.now())
				.amount(new MoneyValue(10, SiteCurrency.USD))
				.balanceType(BalanceTypeValue.AVAILABLE)
				.availableBalancesAfter([new MoneyValue(100, SiteCurrency.USD)])
				.build()
	}

	static notADepositEvent() {
		return WithdrawalEvent.builder().build()
	}

	static aDepositEvent(SiteCurrency currency) {
		return DepositEvent.builder()
				.stepId(1L)
				.transactionId(1L)
				.accountId(1L)
				.profileId(1L)
				.creationTime(Instant.now())
				.amount(new MoneyValue(10, currency))
				.balanceType(BalanceTypeValue.AVAILABLE)
				.availableBalancesAfter([new MoneyValue(100, SiteCurrency.USD)])
				.build()
	}

	static aDepositIssueFoundEventNoOrderManual() {
		return aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.MANUAL)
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
