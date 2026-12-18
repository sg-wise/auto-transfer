package com.transferwise.autotransfer.integration

import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.client.ninjas.NinjasClient
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.integration.common.AccountTestBuilder
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent
import com.transferwise.autotransfer.persistence.model.AutoTransfer
import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositTaskProcessor
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.publictransfer.api.TransferStatus
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferAttributeDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.wise.balance.interfaces.event.v2.DepositEvent
import com.wise.balance.interfaces.response.WithdrawalResponse
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.TransactionStateValue
import com.wise.balance.interfaces.vo.TransactionTypeValue
import org.springframework.beans.factory.annotation.Autowired
import reactor.core.publisher.Mono
import spock.lang.Unroll
import com.transferwise.autotransfer.receiveonly.tasks.IndiaReceiveOnlyProfileHandler

import java.time.Duration
import java.time.temporal.ChronoUnit

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyBoolean
import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class ReceiveOnlyAutoTransferIntegrationTest extends BaseIntegrationSpec {

    @Autowired
    BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    def setup() {
        testTaskHelper.makeDelayedTasksInstant()
    }

    def "Automatically create transfer to pay out on deposit events to receive-only accounts with session funding #sessionFunding"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofUsCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateUsRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.USD), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.USD.name(), payoutAccount.id)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(Optional.of(payoutAccount)).when(accountDetailsClient).getDefaultAccount(argThat({ it.userId == profile.userId && it.currency == SiteCurrency.USD }))
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.USD, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(any(), any())
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
            doReturn(sessionFunding).when(features).assignForProfile(eq(SessionBalanceFundingToggle.SESSION_BASED_BALANCE_FUNDING), eq(profileId))
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED))).when(transferClient).findById(any())
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.eventId && it.profileId == profile.id &&
                            it.source.sourceType == AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT &&
                            it.source.sourceMetadata &&
                            it.source.sourceMetadata["DEPOSIT_EVENT_STEP_ID"] == depositEvent.getStepId().toString() &&
                            it.source.sourceMetadata["DEPOSIT_EVENT_CHANNEL"] == depositEvent.getChannel().getName() &&
                            it.source.sourceMetadata["DEPOSIT_EVENT_CHANNEL_REFERENCE"] == depositEvent.getChannel().getReferenceId() &&
                            it.createdTransfer &&
                            it.createdTransfer.id == transfer.id &&
                            it.createdTransfer.quoteUuid == quote.id &&
                            it.createdTransfer.sourceCurrency == transfer.sourceCurrency &&
                            it.createdTransfer.targetCurrency == transfer.targetCurrency &&
                            it.createdTransfer.targetRecipientId == transfer.targetAccount
                    }
            }

        and: "Auto transfer created record is persisted"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                var record = autoTransferRepository.findFirstByTransferIdOrderByIdDesc(transfer.id)
                return record.isPresent() &&
                    record.get().getFlowType() == AutoTransfer.FlowType.RECEIVE_ONLY_PAYOUT.name() &&
                    record.get().getSourceEventId() == depositEvent.stepId.toString() &&
                    record.get().getSourceEventType() == AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT.name() &&
                    record.get().sourceEventMetadata &&
                    record.get().getProfileId() == depositEvent.getProfileId() &&
                    jsonConverter.toObject(record.get().sourceEventMetadata, DepositEvent.class) == depositEvent
            }

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id &&
                    it.quoteUuid == quote.id &&
                    it.userId == profile.userId &&
                    it.transferAttributes &&
                    it.transferAttributes*.type.contains("USER_CANCELLATION") &&
                    it.transferAttributes*.value.contains("FORBIDDEN")
            }), any(UUID.class))

            verify(payinServiceClient, times(sessionFunding ? 0 : 1)).makePayment(org.mockito.ArgumentMatchers.argThat {
                it?.transferId == transfer.id && it.profileId == profileId && it.payinSessionId == transfer.payinSessionId
            })
            verify(payinServiceClient, times(sessionFunding ? 1 : 0)).processBalancePayin(org.mockito.ArgumentMatchers.argThat {
                it?.transferId == transfer.id && it.profileId == profileId && it.payinSessionId == transfer.payinSessionId
            })

        and: "RECEIVE_ONLY_COMPLIANCE_CHECK task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

        then:
            noExceptionThrown()

        where:
            sessionFunding << [false, true]
    }

    def "Do not create transfer if deposit-event corresponds to a refund due to transfer cancellation"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = anIndianBusinessProfile(profileId)
            def withdrawalResponse = aWithdrawalResponse()
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()

        and: "profile is RECEIVE_ONLY"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))

        and: "auto transfer record exists"
            persistAutoTransferRecord(depositEvent, 12345L)

        and: "Deposit event is linked to a transfer in refunded state"
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(Optional.of(aTransferDto(999L, RequestStateName.REFUNDED))).when(transferClient).findById(any())
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(Optional.of(NinjasClient.AddTransferTagResponse.builder().success(true).build())).when(ninjasClient).addTransferTag(999L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_TRANSFER_CANCEL)
            doReturn(withdrawalResponse).when(balanceClient).createWithdrawal(any(), any(), any())

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "Transfer is not created"
            verify(publicTransferClient, times(0)).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, times(0)).makePayment(any())

        and: "Transfer tag is added"
            verify(ninjasClient, times(1)).addTransferTag(999L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_TRANSFER_CANCEL)

        and: "Balance withdrawal record is persisted"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                var record = balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.getId())
                return record.isPresent() &&
                    record.get().getWithdrawalTransactionId() == withdrawalResponse.getId()
            }

        and: "RECEIVE_ONLY_COMPLIANCE_CHECK task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

        then:
            noExceptionThrown()
    }

    def "Create transfer to an EmptyRecipient on deposit events if receive-only profile doesnt have a default recipient configured"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofUsCustomer().build()
            def emptyRecipient =
                AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).withCurrency(SiteCurrency.USD).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.USD), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.USD.name(), emptyRecipient.id)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()

        and: "no default recipient exists for user"
            doReturn(Optional.empty()).when(accountDetailsClient).getDefaultAccount(any())
        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.USD, depositEvent.target.amount.value, profile, emptyRecipient.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(emptyRecipient).when(accountDetailsClient).createAccount(any())
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED))).when(transferClient).findById(any())
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
        and: "Transfer is setup to empty recipient"
            doReturn(transfer).when(publicTransferClient).createTransfer(any(), any())
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.eventId && it.profileId == profile.id && it.source.sourceType == AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT
                    }
            }

        and: "Empty recipient is created"
            verify(accountDetailsClient, times(1)).createAccount(argThat({
                it.active &&
                    it.currency == SiteCurrency.USD.getCode() &&
                    it.type == AccountDetailsType.Empty.name()
            }))

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == emptyRecipient.id
            }), any(UUID.class))

            verify(payinServiceClient, times(1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })

        and: "RECEIVE_ONLY_COMPLIANCE_CHECK task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

        then:
            noExceptionThrown()
    }

    def "Do not create transfer if deposit-event corresponds to a profile tagged with SKIP_AUTO_TRANSFER_FOR_PROFILE"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId

        and: "profile is RECEIVE_ONLY"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
        and:
            doReturn(true).when(features).isEnabledForProfile(eq("SKIP_AUTO_TRANSFER_FOR_PROFILE"), eq(depositEvent.getProfileId()))

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "Transfer is not created"
            verify(transferClient, times(0)).findById(any())
            verify(inrOrchestratorClient, times(0)).getAmountLimits(any())
            verify(publicTransferClient, times(0)).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, times(0)).makePayment(any())

        then:
            noExceptionThrown()
    }

    @Unroll
    def "Do not create transfer if deposit-event contains an invalid amount (exceeds limit)"() {
        given:
            def depositEvent = EventFactory.DepositEventBuilder.aDepositEvent()
                .withSourceAmount(new MoneyValue(BigDecimal.valueOf(amount), currency))
                .build()
            def profileId = depositEvent.profileId
            def profile = anIndianBusinessProfile(profileId)
            def withdrawalResponse = aWithdrawalResponse()
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def transfer = aTransferDto(1L, RequestStateName.TRANSFERRED, transferAttributes, profileId, amount, currency.name())
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(amountLimit).successful(true).build()

        and: "profile is RECEIVE_ONLY"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))

        and:
            doReturn(Optional.of(transfer)).when(transferClient).findById(any())
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(withdrawalResponse).when(balanceClient).createWithdrawal(any(), any(), any())
            doReturn(Optional.of(NinjasClient.AddTransferTagResponse.builder().success(true).build())).when(ninjasClient).addTransferTag(1L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_INVALID_DEPOSIT_AMOUNT)

        and: "fetches notification metadata"
            doReturn(Optional.of("Rich guy")).when(payinServiceClient).getSenderName(depositEventTransferId)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doNothing().when(kafkaNotificationClient).sendNotification(any())

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "fetches transfer details and performs balance withdrawal"
            verify(transferClient, times(2)).findById(any())
            verify(balanceClient, times(1)).createWithdrawal(any(), any(), any())

        and: "Transfer is not created"
            verify(publicTransferClient, times(0)).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, times(0)).makePayment(any())

        and: "Transfer tag is added"
            verify(ninjasClient, times(1)).addTransferTag(1L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_INVALID_DEPOSIT_AMOUNT)

        and: "Balance withdrawal record is persisted"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                var record = balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.getId())
                return record.isPresent() &&
                    record.get().getWithdrawalTransactionId() == withdrawalResponse.getId()
            }

        and: "Cancellation notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy" &&
                it.notificationId == "transfer-invalid-inr-cancelled" &&
                it.profileId == depositEvent.profileId &&
                it.payload.transferId == transfer.id &&
                it.payload.amountLimit == amountLimitType &&
                it.payload.limitAmount.amount == amountLimit
            }))

        then:
            noExceptionThrown()

        where:
            currency         | amount | amountLimitType | amountLimit
            SiteCurrency.USD | 10001  | "maximum"       | BigDecimal.valueOf(10000)
            SiteCurrency.EUR | 9001   | "maximum"       | BigDecimal.valueOf(9000)
            SiteCurrency.GBP | 7501   | "maximum"       | BigDecimal.valueOf(7500)
            SiteCurrency.USD | 1      | "minimum"       | BigDecimal.valueOf(5)
            SiteCurrency.EUR | 1      | "minimum"       | BigDecimal.valueOf(5)
            SiteCurrency.GBP | 1      | "minimum"       | BigDecimal.valueOf(5)
    }

    @Unroll
    def "Do not create transfer if deposit-event contains a valid amount but already has prior transfers"() {
        given:
            def depositEvent = EventFactory.DepositEventBuilder.aDepositEvent()
                .withSourceAmount(new MoneyValue(BigDecimal.valueOf(amount), currency))
                .build()
            def profileId = depositEvent.profileId
            def profile = anIndianBusinessProfile(profileId)
            def withdrawalResponse = aWithdrawalResponse()
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def transfer = aTransferDto(1L, RequestStateName.TRANSFERRED, transferAttributes, profileId, amount, currency.name())
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is RECEIVE_ONLY"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
        and: "transfers exist and feature is assigned"
            autoTransferRepository.save(AutoTransfer.builder().profileId(profileId).transferId(1234L)
                .sourceEventType("anything").flowType("anything").sourceEventId("anything")
                .sourceEventMetadata("anything").build())
            doReturn(true).when(features).assignForProfile(eq(ReceiveOnlyDepositTaskProcessor.FEE_CREDITS_FOR_FIRST_TRANSFER), eq(profileId))
            doReturn(true).when(features).isEnabledForProfile(eq(ReceiveOnlyDepositTaskProcessor.FEE_CREDITS_FOR_FIRST_TRANSFER), eq(profileId))
        and:
            doReturn(Optional.of(transfer)).when(transferClient).findById(any())
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(withdrawalResponse).when(balanceClient).createWithdrawal(any(), any(), any())
            doReturn(Optional.of(NinjasClient.AddTransferTagResponse.builder().success(true).build())).when(ninjasClient).addTransferTag(1L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_INVALID_DEPOSIT_AMOUNT)

        and: "fetches notification metadata"
            doReturn(Optional.of("Rich guy")).when(payinServiceClient).getSenderName(depositEventTransferId)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doNothing().when(kafkaNotificationClient).sendNotification(any())

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "fetches transfer details and performs balance withdrawal"
            verify(transferClient, times(2)).findById(any())
            verify(balanceClient, times(1)).createWithdrawal(any(), any(), any())

        and: "Transfer is not created"
            verify(publicTransferClient, times(0)).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, times(0)).makePayment(any())

        and: "Transfer tag is added"
            verify(ninjasClient, times(1)).addTransferTag(1L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_INVALID_DEPOSIT_AMOUNT)

        and: "Balance withdrawal record is persisted"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                var record = balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.getId())
                return record.isPresent() &&
                    record.get().getWithdrawalTransactionId() == withdrawalResponse.getId()
            }

        and: "Cancellation notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy" &&
                it.notificationId == "transfer-invalid-inr-cancelled" &&
                it.profileId == depositEvent.profileId &&
                it.payload.transferId == transfer.id &&
                it.payload.amountLimit == amountLimitType &&
                it.payload.limitAmount.amount == amountLimit
            }))

        then:
            noExceptionThrown()

        where:
            currency         | amount | amountLimitType | amountLimit
            SiteCurrency.USD | 1      | "minimum"       | BigDecimal.valueOf(5)
            SiteCurrency.EUR | 1      | "minimum"       | BigDecimal.valueOf(5)
            SiteCurrency.GBP | 1      | "minimum"       | BigDecimal.valueOf(5)
    }

    def "Do not create transfer if deposit-event contains an invalid deposit currency"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = anIndianBusinessProfile(profileId)

        and: "profile is RECEIVE_ONLY"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))

        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(Optional.of(aTransferDto(1L, RequestStateName.TRANSFERRED, null, profileId, 100.0, SiteCurrency.PKR.name()))).when(transferClient).findById(any())
            doReturn(aWithdrawalResponse()).when(balanceClient).createWithdrawal(any(), any(), any())

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "Transfer is not created"
            verify(transferClient, times(2)).findById(any())
            verify(publicTransferClient, times(0)).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, times(0)).makePayment(any())

        then:
            noExceptionThrown()
    }

    def "Skips auto transfer processing for microdeposits and runs compliance check"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofUsCustomer().build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(0.5), SiteCurrency.USD), 0.05)
            def depositTransfer = aTransferDto(1L, RequestStateName.TRANSFERRED, null, profileId, 0.5, SiteCurrency.USD.name(), quote.id)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()

        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(Optional.of(depositTransfer)).when(transferClient).findById(any())
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "Transfer is not created or funded"
            verify(publicTransferClient, times(0)).createTransfer(any(), any())
            verify(payinServiceClient, times(0)).makePayment(any())

        and: "RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

        then:
            noExceptionThrown()
    }

    def "Refunds to sender for microdeposits after compliance check returns non empty balances"() {
        given:
            // Deposit event source currency is GBP and we only refund based on the event if the event currency and balance currency are
            // the same.
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofUsCustomer().build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(0.5), SiteCurrency.GBP), 0.05)
            def depositTransfer = aTransferDto(1L, RequestStateName.TRANSFERRED, null, profileId, 0.5, SiteCurrency.GBP.name(), quote.id)
            def withdrawalResponse = aWithdrawalResponse()
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()

        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(Optional.of(depositTransfer)).when(transferClient).findById(any())
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK), anyBoolean())
            doReturn(withdrawalResponse).when(balanceClient).createWithdrawal(any(), any(), any())

        and: "Returns non zero balance and then returns zero balance after withdrawal is successful"
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.GBP, BigDecimal.valueOf(0.5))))
                .doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.GBP)))
                .when(balanceClient).getActiveAccount(eq(profileId))

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_MICRO_DEPOSIT_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

        and: "fetches transfer details and performs balance withdrawal"
            verify(transferClient, times(2)).findById(any())
            verify(balanceClient, times(1)).createWithdrawal(any(), any(), any())

        and: "Transfer is not created"
            verify(publicTransferClient, times(0)).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, times(0)).makePayment(any())

        and: "Balance withdrawal record is persisted"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                var record = balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.getId())
                return record.isPresent() &&
                    record.get().getWithdrawalTransactionId() == withdrawalResponse.getId()
            }

        and: "RECEIVE_ONLY_COMPLIANCE_CHECK task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

        then:
            noExceptionThrown()
    }

    @Unroll
    def "Cancel and refund transfer if deposit-event contains an invalid source currency"() {
        given:
            def depositEvent = EventFactory.DepositEventBuilder.aDepositEvent()
                .withSourceAmount(new MoneyValue(BigDecimal.valueOf(100L), currency))
                .build()
            def profileId = depositEvent.profileId
            def profile = anIndianBusinessProfile(profileId)
            def withdrawalResponse = aWithdrawalResponse()
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def transfer = aTransferDto(1L, RequestStateName.TRANSFERRED, transferAttributes, profileId, 100L, currency.name())

        and: "profile is RECEIVE_ONLY"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))

        and:
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(Optional.of(transfer)).when(transferClient).findById(any())
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
            doReturn(withdrawalResponse).when(balanceClient).createWithdrawal(any(), any(), any())
            doReturn(Optional.of(NinjasClient.AddTransferTagResponse.builder().success(true).build())).when(ninjasClient).addTransferTag(1L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_BLACKLISTED_CURRENCY)

        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "fetches transfer details and performs balance withdrawal"
            verify(transferClient, times(2)).findById(any())
            verify(balanceClient, times(1)).createWithdrawal(any(), any(), any())

        and: "Transfer is not created"
            verify(publicTransferClient, times(0)).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, times(0)).makePayment(any())

        and: "Transfer tag is added"
            verify(ninjasClient, times(1)).addTransferTag(1L, IndiaReceiveOnlyProfileHandler.RECEIVE_INR_BLACKLISTED_CURRENCY)

        and: "Balance withdrawal record is persisted"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                var record = balanceDepositWithdrawalRepository.findFirstByWithdrawalTransactionIdOrderByIdDesc(withdrawalResponse.getId())
                return record.isPresent() &&
                    record.get().getWithdrawalTransactionId() == withdrawalResponse.getId()
            }

        then:
            noExceptionThrown()

        where:
            currency << [SiteCurrency.PKR, SiteCurrency.INR]
    }

    def aQuote(profileId, source, target, fee) {
        QuoteResponseFactory.aQuoteResponse(
            "quote-1",
            profileId,
            source,
            target,
            fee
        )
    }

    def static aTransfer(quoteId, sourceCcy, targetCcy, targetAccount) {
        new PublicTransferDto(
            id: TestIdSequenceProvider.nextId,
            payinSessionId: UUID.randomUUID().toString(),
            quoteUuid: quoteId,
            sourceCurrency: sourceCcy,
            targetCurrency: targetCcy,
            targetAccount: targetAccount,
            status: TransferStatus.INCOMING_PAYMENT_WAITING
        )
    }

    def static aWithdrawalResponse() {
        WithdrawalResponse.builder()
            .type(TransactionTypeValue.WITHDRAWAL)
            .state(TransactionStateValue.COMPLETED)
            .transactionId(111L)
            .amount(new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD))
            .debits(Collections.emptyList())
            .build()
    }

    def persistAutoTransferRecord(depositEvent, transferId) {
        autoTransferRepository.save(AutoTransfer.builder()
            .sourceEventType(AutoTransfer.SourceEventType.BALANCE_DEPOSIT_EVENT.name())
            .sourceEventId(depositEvent.getStepId().toString())
            .sourceEventMetadata(jsonConverter.fromObject(depositEvent))
            .flowType(AutoTransfer.FlowType.RECEIVE_ONLY_PAYOUT.name())
            .transferId(transferId)
            .build())
    }

    def anIndianBusinessProfile(profileId) {
        BusinessProfile.builder().id(profileId).address(Address.builder().countryIso2Code("IN").countryIso3Code("ind").build()).build()
    }
}
