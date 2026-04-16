package com.transferwise.autotransfer.factory

import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.model.ExcessMoneyTransferCheckEvent
import com.transferwise.autotransfer.model.ExcessMoneyTransferFailedEvent
import com.transferwise.balance.investments.api.event.InvestedBalanceInvestmentStateChangeEvent
import com.transferwise.autotransfer.model.DepositIssueParams
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.DepositIssueFoundEvent
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileUpdatedEvent
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.event.v2.MovementEvent
import com.wise.balance.interfaces.event.v2.ReservationReleaseEvent
import com.wise.balance.interfaces.event.v2.WithdrawalEvent
import com.wise.balance.interfaces.vo.*

import java.time.Instant
import java.time.temporal.ChronoUnit

class EventFactory {

    static class MovementEventBuilder {
        private MovementEvent event

        static aMovementEvent() {
            def builder = new MovementEventBuilder()
            builder.event = new MovementEvent(
                stepId: TestIdSequenceProvider.nextId,
                transactionId: TestIdSequenceProvider.nextId,
                accountId: TestIdSequenceProvider.nextId,
                profileId: TestIdSequenceProvider.nextId,
                creatorProfileId: TestIdSequenceProvider.nextId,
                creationTime: Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                channel: aChannelValue(),
                rate: aRateValue(),
                fee: aFeeInformationValue(),
                source: anExternalLedgerEntryValue(),
                target: aBalanceLedgerEntryValue(),
                priceDecisionReferenceId: null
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
            event.channel = channelValue
            return this
        }

        def withProfileId(Long profileId) {
            event.profileId = profileId
            return this
        }

        def withAccountId(Long accountId) {
            event.accountId = accountId
            return this
        }

        def withTransactionId(Long transactionId) {
            event.transactionId = transactionId
            return this
        }

        def withChannelName(String name) {
            event.channel.name = name
            return this
        }

        def withChannelReferenceId(String channelRef) {
            event.channel.referenceId = channelRef
            return this
        }

        def withStepId(Long stepId) {
            event.stepId = stepId
            return this
        }

        def withSourceAmount(MoneyValue sourceAmount) {
            event.source.amount = sourceAmount
            return this
        }

        def withPriceDecisionReferenceId(String priceDecisionReferenceId) {
            event.priceDecisionReferenceId = priceDecisionReferenceId
            return this
        }

        def MovementEvent build() {
            return event
        }
    }

    static MovementEvent aMovementEvent() {
        return MovementEventBuilder.aMovementEvent().build()
    }

    static class ReservationReleaseEventBuilder {
        private ReservationReleaseEvent event

        static aReservationReleaseEvent() {
            def builder = new ReservationReleaseEventBuilder()
            builder.event = new ReservationReleaseEvent(
                stepId: TestIdSequenceProvider.nextId,
                transactionId: TestIdSequenceProvider.nextId,
                accountId: TestIdSequenceProvider.nextId,
                profileId: TestIdSequenceProvider.nextId,
                creatorProfileId: TestIdSequenceProvider.nextId,
                creationTime: Instant.now().plusMillis(500).truncatedTo(ChronoUnit.MILLIS),
                channel: aChannelValue(),
                rate: aRateValue(),
                fee: aFeeInformationValue(),
                source: anExternalLedgerEntryValue(),
                target: aBalanceLedgerEntryValue(),
                promisedAmount: amount(new BigDecimal(10), SiteCurrency.GBP)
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
            event.channel = channelValue
            return this
        }

        def withProfileId(Long profileId) {
            event.profileId = profileId
            return this
        }

        def withAccountId(Long accountId) {
            event.accountId = accountId
            return this
        }

        def withTransactionId(Long transactionId) {
            event.transactionId = transactionId
            return this
        }

        def withChannelName(String name) {
            event.channel.name = name
            return this
        }

        def withChannelReferenceId(String channelRef) {
            event.channel.referenceId = channelRef
            return this
        }

        def withStepId(Long stepId) {
            event.stepId = stepId
            return this
        }

        def withSourceAmount(MoneyValue sourceAmount) {
            event.source.amount = sourceAmount
            return this
        }

        def ReservationReleaseEvent build() {
            return event
        }

    }

    static ReservationReleaseEvent aReservationReleaseEvent() {
        return ReservationReleaseEventBuilder.aReservationReleaseEvent().build()
    }

    static class InvestedBalanceInvestmentStateChangeEventBuilder {
        private InvestedBalanceInvestmentStateChangeEvent event

        static aInvestedBalanceInvestmentStateChangeEvent() {
            def builder = new InvestedBalanceInvestmentStateChangeEventBuilder()
            builder.event = new InvestedBalanceInvestmentStateChangeEvent(
                balanceId : 1L,
                newState : "INVESTED",
                profileId : 10L,
                changedAt : Instant.now(),
                configuredInvestmentProductId : "product-id",
                configuredInvestmentProductType : "product-type"

            )
            return builder
        }

        def withBalanceId(long balanceId) {
            this.event.balanceId = balanceId
            return this
        }

        def withNewState(String newState) {
            this.event.newState = newState
            return this
        }

        def withProfileId(Long profileId) {
            this.event.profileId = profileId
            return this
        }

        def withChangedAt(Instant changedAt) {
            this.event.changedAt = changedAt
            return this
        }

        def withConfiguredInvestmentProductId(String productId) {
            this.event.configuredInvestmentProductId = productId
            return this
        }

        def withConfiguredInvestmentProductType(String productType) {
            this.event.configuredInvestmentProductType = productType
            return this
        }

        def InvestedBalanceInvestmentStateChangeEvent build() {
            return event
        }
    }

    static InvestedBalanceInvestmentStateChangeEvent aInvestedBalanceInvestmentStateChangeEvent() {
        return InvestedBalanceInvestmentStateChangeEventBuilder.aInvestedBalanceInvestmentStateChangeEvent().build()
    }

    static class ProfileUpdatedEventBuilder {
        private ProfileUpdatedEvent event

        static aProfileUpdatedEvent() {
            def builder = new ProfileUpdatedEventBuilder()
            builder.event = new ProfileUpdatedEvent(
                oldProfile : aProfile(),
                newProfile : aProfile(),
                updatedPropertyNames : aUpdatedPropertyNames(),
                actor : null,
                context : null,
                updaterClientId : null

            )
            return builder
        }

        static Profile aProfile() {
            return ProfileFactory.aProfileWithProperties()
        }

        static List<String> aUpdatedPropertyNames() {
            return List.of()
        }

        def withOldProfile(Profile oldProfile) {
            event.oldProfile = oldProfile
            return this
        }

        def withNewProfile(Profile newProfile) {
            event.newProfile = newProfile
            return this
        }

        def withUpdatedPropertyNames(List<String> updatedPropertyNames) {
            event.updatedPropertyNames = updatedPropertyNames
            return this
        }

        def ProfileUpdatedEvent build() {
            return event
        }

    }

    static ProfileUpdatedEvent aProfileUpdatedEvent() {
        return ProfileUpdatedEventBuilder.aProfileUpdatedEvent().build()
    }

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
            event.channel = channelValue
            return this
        }

        def withProfileId(Long profileId) {
            event.profileId = profileId
            return this
        }

        def withAccountId(Long accountId) {
            event.accountId = accountId
            return this
        }

        def withTransactionId(Long transactionId) {
            event.transactionId = transactionId
            return this
        }

        def withChannelName(String name) {
            event.channel.name = name
            return this
        }

        def withChannelReferenceId(String channelRef) {
            event.channel.referenceId = channelRef
            return this
        }

        def withStepId(Long stepId) {
            event.stepId = stepId
            return this
        }

        def withSourceAmount(MoneyValue sourceAmount) {
            event.source.amount = sourceAmount
            return this
        }

        def withTargetBalanceId(Long balanceId) {
            event.target = LedgerEntryValue.balance(
                event.target.amount,
                balanceId,
                BalanceTypeValue.STANDARD.name(),
                1,
                LedgerTypeValue.AVAILABLE.name(),
                event.target.amount,
                event.target.amount,
                event.target.amount
            )
            return this
        }

        def withTargetAmount(MoneyValue targetAmount) {
            event.target = LedgerEntryValue.balance(
                targetAmount,
                event.target instanceof BalanceLedgerEntryValue ? ((BalanceLedgerEntryValue) event.target).balanceId : 1L,
                BalanceTypeValue.STANDARD.name(),
                1,
                LedgerTypeValue.AVAILABLE.name(),
                targetAmount,
                targetAmount,
                targetAmount
            )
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
            return aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.MANUAL)
        }

        static aDepositIssueFoundEventNoOrderAsa() {
            return aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT)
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
            event.createSenderAccount = value
            return this
        }

        def withIsAutoRefundable(Boolean value) {
            event.isAutoRefundable = value
            return this
        }

        def build() {
            return event
        }
    }

    static class DepositIssueFoundEventParamsFactory {

        static DepositIssueParams create(DepositIssueFoundEvent event, Boolean overrideProblematicTagCheck) {
            return DepositIssueParams.builder()
                .eventId(event.getEventId())
                .bankTransactionId(event.getBankTransactionId())
                .transferId(event.getTransferId())
                .currency(event.getCurrency())
                .amount(event.getAmount())
                .senderProfileId(event.getSenderProfileId())
                .issueType(event.getIssueType())
                .identifiedBy(event.getIdentifiedBy())
                .createSenderAccount(event.getCreateSenderAccount())
                .bankAccountId(event.getBankAccountId())
                .isAutoRefundable(event.getIsAutoRefundable())
                .shouldRefundDirectly(event.getShouldRefundDirectly())
                .linkAsLossRefund(overrideProblematicTagCheck)
                .build()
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
            event.profileId = profileId
            return this
        }

        WithdrawalEvent build() {
            return event
        }
    }

    static WithdrawalEvent aWithdrawalEvent() {
        return WithdrawalEventBuilder.aWithdrawalEvent().build()
    }

    static ExcessMoneyTransferCheckEvent aExcessMoneyTransferCheckEvent() {
        return ExcessMoneyTransferCheckEvent.builder()
                .excessMoneyTransferId(10L)
                .excessMoneyProfileId(20L)
                .eventTriggerCurrency(SiteCurrency.SGD)
                .build()
    }

    static ExcessMoneyTransferFailedEvent aExcessMoneyTransferFailedEvent(SiteCurrency currency = SiteCurrency.SGD) {
        return ExcessMoneyTransferFailedEvent.builder()
                .excessMoneyProfileId(20L)
                .eventTriggerCurrency(currency)
                .build()
    }
}
