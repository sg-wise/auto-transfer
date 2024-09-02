package com.transferwise.autotransfer.factory

import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.DepositIssueFoundEvent
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.event.v2.WithdrawalEvent
import com.wise.balance.interfaces.vo.*

import java.time.Instant
import java.time.temporal.ChronoUnit

class EventFactory {

    static class DepositEventBuilder {
        private DepositEvent event

        static aDepositEvent() {
            def builder = new DepositEventBuilder()
            builder.event = new DepositEvent(
                stepId: TestIdSequenceProvider.nextId,
                transactionId: TestIdSequenceProvider.nextId,
                accountId: TestIdSequenceProvider.nextId,
                profileId: TestIdSequenceProvider.nextId,
                creationTime: Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                channel: aChannelValue(),
                rate: aRateValue(),
                fee: aFeeInformationValue(),
                source: anExternalLedgerEntryValue(),
                target: aBalanceLedgerEntryValue()
            )
            return builder
        }

        static ChannelValue aChannelValue() {
            new ChannelValue("TRANSFER", "12345")
        }

        static FeeInformationValue aFeeInformationValue() {
            new FeeInformationValue(amount(new BigDecimal(10), SiteCurrency.GBP), amount(new BigDecimal(10), SiteCurrency.USD))
        }

        static LedgerEntryValue anExternalLedgerEntryValue() {
            LedgerEntryValue.external(amount(new BigDecimal(10), SiteCurrency.GBP))
        }

        static RateValue aRateValue() {
            new RateValue(BigDecimal.TEN, Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS))
        }

        static MoneyValue amount(BigDecimal amount, SiteCurrency currency) {
            new MoneyValue(amount, currency)
        }

        static LedgerEntryValue aBalanceLedgerEntryValue() {
            LedgerEntryValue.balance(
                amount(new BigDecimal(10), SiteCurrency.GBP),
                1,
                BalanceTypeValue.STANDARD.name(),
                1,
                LedgerTypeValue.AVAILABLE.name(),
                amount(new BigDecimal(10), SiteCurrency.GBP),
                amount(new BigDecimal(10), SiteCurrency.GBP),
                amount(new BigDecimal(10), SiteCurrency.GBP)
            )
        }

        def withChannelValue(ChannelValue channelValue) {
            this.event.channel = channelValue
            return this
        }

        def withProfileId(Long profileId) {
            this.event.profileId = profileId
            return this
        }

        def withAccountId(Long accountId) {
            this.event.accountId = accountId
            return this
        }

        def withTransactionId(Long transactionId) {
            this.event.transactionId = transactionId
            return this
        }

        def withChannelName(String name) {
            this.event.channel.name = name
            return this
        }

        def withChannelReferenceId(String channelRef) {
            this.event.channel.referenceId = channelRef
            return this
        }

        def withStepId(Long stepId) {
            this.event.stepId = stepId
            return this
        }

        def withSourceAmount(MoneyValue sourceAmount) {
            this.event.source.amount = sourceAmount
            return this
        }

        def DepositEvent build() {
            return event
        }
    }

    static DepositEvent aDepositEvent() {
        return DepositEventBuilder.aDepositEvent().build()
    }

    static class DepositIssueFoundEventBuilder {
        private DepositIssueFoundEvent event

        static aDepositIssueFoundEventNoOrderManual() {
            return DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.MANUAL)
        }

        static aDepositIssueFoundEventNoOrderAsa() {
            return DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT)
        }

        static aDepositIssueFoundEvent(DepositIssueType depositIssueType, SenderIdentificationMethod senderIdentificationMethod, Long bankAccountId = 1335L) {
            def builder = new DepositIssueFoundEventBuilder()
            builder.event = new DepositIssueFoundEvent([
                eventId          : UUID.randomUUID(),
                eventTimestamp   : System.currentTimeMillis(),
                bankTransactionId: 1000,
                currency         : "EUR",
                amount           : 11111d,
                senderProfileId  : 678d,
                issueType        : depositIssueType,
                identifiedBy     : senderIdentificationMethod,
                bankAccountId    : bankAccountId,
                isAutoRefundable : false,
                shouldRefundDirectly: false
            ])
            return builder
        }

        def withCreateApprovedSender(Boolean value) {
            this.event.createSenderAccount = value
            return this
        }

        def withIsAutoRefundable(Boolean value) {
            this.event.isAutoRefundable = value
            return this
        }

        def build() {
            return this.event
        }
    }

    static class WithdrawalEventBuilder {
        private WithdrawalEvent event

        static aWithdrawalEvent() {
            def builder = new WithdrawalEventBuilder()

            builder.event = new WithdrawalEvent(
                stepId: TestIdSequenceProvider.nextId,
                transactionId: TestIdSequenceProvider.nextId,
                accountId: TestIdSequenceProvider.nextId,
                profileId: TestIdSequenceProvider.nextId,
                creationTime: Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                channel: aChannelValue(),
                rate: aRateValue(),
                fee: aFeeInformationValue(),
                source: anExternalLedgerEntryValue(),
                target: aBalanceLedgerEntryValue()
            )

            return builder
        }

        static ChannelValue aChannelValue() {
            new ChannelValue("TRANSFER", "12345")
        }

        static RateValue aRateValue() {
            new RateValue(BigDecimal.TEN, Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS))
        }

        static FeeInformationValue aFeeInformationValue() {
            new FeeInformationValue(amount(new BigDecimal(10), SiteCurrency.GBP), amount(new BigDecimal(10), SiteCurrency.USD))
        }

        static LedgerEntryValue anExternalLedgerEntryValue() {
            LedgerEntryValue.external(amount(new BigDecimal(10), SiteCurrency.GBP))
        }

        static MoneyValue amount(BigDecimal amount, SiteCurrency currency) {
            new MoneyValue(amount, currency)
        }

        static LedgerEntryValue aBalanceLedgerEntryValue() {
            LedgerEntryValue.balance(
                amount(new BigDecimal(10), SiteCurrency.GBP),
                1,
                BalanceTypeValue.STANDARD.name(),
                1,
                LedgerTypeValue.AVAILABLE.name(),
                amount(new BigDecimal(10), SiteCurrency.GBP),
                amount(new BigDecimal(10), SiteCurrency.GBP),
                amount(new BigDecimal(10), SiteCurrency.GBP)
            )
        }


        def withProfileId(Long profileId) {
            this.event.profileId = profileId
            return this
        }

        WithdrawalEvent build() {
            return event
        }
    }
}
