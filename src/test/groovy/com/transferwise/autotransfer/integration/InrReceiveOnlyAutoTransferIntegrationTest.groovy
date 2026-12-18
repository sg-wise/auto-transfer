package com.transferwise.autotransfer.integration

import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.selfservice.SelfServiceClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.integration.common.AccountTestBuilder
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger
import com.transferwise.autotransfer.receiveonly.tasks.IndiaReceiveOnlyProfileHandler
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositTaskProcessor
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams

import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeResult
import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse
import com.transferwise.inrorchestrator.interfaces.response.PayoutInfoResponse
import com.transferwise.inrorchestrator.interfaces.response.VerifiedAccountResponse
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.publictransfer.api.TransferStatus
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferAttributeDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import com.wise.balance.interfaces.vo.MoneyValue
import org.springframework.web.client.HttpClientErrorException
import reactor.core.publisher.Mono
import spock.lang.Unroll

import java.time.Duration
import java.time.temporal.ChronoUnit

import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.AUTO_TRANSFER_PAYMENT_REF
import static org.awaitility.Awaitility.await
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyBoolean
import static org.mockito.ArgumentMatchers.argThat
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.doThrow
import static org.mockito.Mockito.inOrder
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class InrReceiveOnlyAutoTransferIntegrationTest extends BaseIntegrationSpec {

    def setup() {
        testTaskHelper.makeDelayedTasksInstant()
    }

    def "Happy scenario - Automatically create transfer to pay out on deposit events to receive-only accounts"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), payoutAccount.id)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def payoutInfoResponse = aPayoutResponse(true)
            def saveTransferPurposeResponse = SaveTransferPurposeResult.builder().successful(true).build()
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "quote + transfer is created successfully"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(argThat({ it.paymentReference == "Sender someone" }), any())
        and: "payout info response is successful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
        and: "sends notification"
            doNothing().when(kafkaNotificationClient).sendNotification(any())
        and: "populates the transfer purpose successfully"
            doReturn(Mono.just(saveTransferPurposeResponse)).when(verificationClient).updateTransferPurpose(argThat({ it.transfer.transferId = transfer.id }))
        when: "On Deposit event"
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id &&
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

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id &&
                    it.quoteUuid == quote.id &&
                    it.userId == profile.userId &&
                    it.transferAttributes &&
                    it.transferAttributes*.type.contains("USER_CANCELLATION") &&
                    it.transferAttributes*.value.contains("FORBIDDEN") &&
                    it.transferAttributes*.type.contains("INITIATION_FLOW") &&
                    it.transferAttributes*.value.contains("RECEIVE_INR_TRANSFER")
            }), any(UUID.class))

            verify(payinServiceClient, times(1)).makePayment(argThat {
                it?.transferId == transfer.id && it.profileId == profileId && it.payinSessionId == transfer.payinSessionId
            })

        and: "Transfer purpose is persisted"
            verify(verificationClient, times(1)).updateTransferPurpose(argThat({
                it.transfer.transferId == transfer.id
                it.transferPurposes[0].code == "P0801"
            }))

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy"
                it.notificationId == "borderless-money-received-inr"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == "3456"
                it.payload.fee != null
                it.payload.money != null
                it.payload.moneyReceived != null
            }))

        then:
            noExceptionThrown()
    }

    def "Happy scenario - Automatically create transfer to pay out on deposit events to receive-only accounts when payment reference is present & feature is enabled with session funding #sessionFunding"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), payoutAccount.id)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def payoutInfoResponse = aPayoutResponse(true, null, "Website design")
            def saveTransferPurposeResponse = SaveTransferPurposeResult.builder().successful(true).build()
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "payment reference collection feature is enabled"
            doReturn(true).when(features).isEnabledForProfile(eq(IndiaReceiveOnlyProfileHandler.RECEIVE_INR_PAYMENT_REFERENCE_COLLECTION), eq(profileId))
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "quote + transfer is created successfully"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(argThat({ it.paymentReference == "${payoutInfoResponse.senderName} ${payoutInfoResponse.paymentReference}" }), any())
        and: "payout info response is successful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
            doReturn(sessionFunding).when(features).assignForProfile(eq(SessionBalanceFundingToggle.SESSION_BASED_BALANCE_FUNDING), eq(profileId))
        and: "sends notification"
            doNothing().when(kafkaNotificationClient).sendNotification(any())
        and: "links transfer to payment reference"
            doReturn(Mono.just(Boolean.TRUE)).when(inrOrchestratorClient).linkTransferToPaymentReference(eq(transfer.id), eq(Long.parseLong(depositEvent.channel.referenceId)))
        and: "populates the transfer purpose successfully"
            doReturn(Mono.just(saveTransferPurposeResponse)).when(verificationClient).updateTransferPurpose(argThat({ it.transfer.transferId = transfer.id }))
        and: "balance check returns empty balances"
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
            doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id &&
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

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id &&
                    it.quoteUuid == quote.id &&
                    it.userId == profile.userId &&
                    it.paymentReference == "${payoutInfoResponse.senderName} ${payoutInfoResponse.paymentReference}" &&
                    it.transferAttributes &&
                    it.transferAttributes*.type.contains("USER_CANCELLATION") &&
                    it.transferAttributes*.value.contains("FORBIDDEN") &&
                    it.transferAttributes*.type.contains("INITIATION_FLOW") &&
                    it.transferAttributes*.value.contains("RECEIVE_INR_TRANSFER")
            }), any(UUID.class))

            verify(payinServiceClient, times(sessionFunding ? 0 : 1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })
            verify(payinServiceClient, times(sessionFunding ? 1 : 0)).processBalancePayin(org.mockito.ArgumentMatchers.argThat {
                it?.transferId == transfer.id && it.profileId == profileId && it.payinSessionId == transfer.payinSessionId
            })

        and: "Transfer purpose is persisted"
            verify(verificationClient, times(1)).updateTransferPurpose(argThat({
                it.transfer.transferId == transfer.id
                it.transferPurposes[0].code == "P0801"
            }))

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy"
                it.notificationId == "borderless-money-received-inr"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == "3456"
                it.payload.fee != null
                it.payload.money != null
                it.payload.moneyReceived != null
            }))

        and: "RECEIVE_ONLY_COMPLIANCE_CHECK task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_COMPLIANCE_CHECK.name(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), 10)

        then:
            noExceptionThrown()

        where:
            sessionFunding << [false, true]
    }

    def "Happy scenario - Automatically create transfer to pay out on deposit events to receive-only accounts for balance transfer payin"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), payoutAccount.id)
            def payoutInfoResponse = aPayoutResponse(true)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_DEPOSIT.name()))
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes, profileId))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "quote + transfer is created successfully"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(argThat({ it.paymentReference == "Sender someone" }), any())
        and: "payout info response is successful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
        and: "sends notification"
            doNothing().when(kafkaNotificationClient).sendNotification(any())
        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id &&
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

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id &&
                    it.quoteUuid == quote.id &&
                    it.userId == profile.userId &&
                    it.transferAttributes &&
                    it.transferAttributes*.type.contains("USER_CANCELLATION") &&
                    it.transferAttributes*.value.contains("FORBIDDEN") &&
                    it.transferAttributes*.type.contains("INITIATION_FLOW") &&
                    it.transferAttributes*.value.contains("RECEIVE_INR_TRANSFER")
            }), any(UUID.class))

            verify(payinServiceClient, times(1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy"
                it.notificationId == "borderless-money-received-inr"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == "3456"
                it.payload.fee != null
                it.payload.money != null
                it.payload.moneyReceived != null
            }))

        then:
            noExceptionThrown()
    }

    def "Unhappy scenario - Create transfer to an EmptyRecipient on deposit events if receive-only profile doesnt have a default recipient configured"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def emptyRecipient =
                AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).withCurrency(SiteCurrency.INR).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), emptyRecipient.id)
            def payoutInfoResponse = aPayoutResponse(true)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes, profileId))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "no verified account exists for user"
            doReturn(Mono.just(VerifiedAccountResponse.failure("SOME_ERROR"))).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
        and: "empty recipient is created"
            doReturn(emptyRecipient).when(accountDetailsClient).createAccount(any())
        and: "Transfer is setup to empty recipient"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, emptyRecipient.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(any(), any())
        and: "payout info response is successful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
        and: "sends notification"
            doNothing().when(kafkaNotificationClient).sendNotification(any())

        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id && it.source.sourceType == AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT
                    }
            }

        and: "Empty recipient is created"
            verify(accountDetailsClient, times(1)).createAccount(argThat({
                it.active &&
                    it.currency == SiteCurrency.INR.getCode() &&
                    it.type == AccountDetailsType.Empty.name()
            }))

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == emptyRecipient.id
            }), any(UUID.class))

            verify(payinServiceClient, times(1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy"
                it.notificationId == "borderless-money-received-inr"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == null
                it.payload.fee != null
                it.payload.money != null
                it.payload.moneyReceived != null
            }))

        then:
            noExceptionThrown()
    }

    def "Unhappy scenario - Create MISSING_PAYMENT_REQUEST self-service before payin, if no payment-request has been linked to deposit"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), payoutAccount.id)
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def payoutInfoResponse = aPayoutResponse(false)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and:
            def inOrder = inOrder(publicTransferClient, selfServiceClient, payinServiceClient)

        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "quote + transfer is created successfully"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(argThat({ it.paymentReference == AUTO_TRANSFER_PAYMENT_REF }), any())

        and: "payout info response is unsuccessful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))

        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())

        and: "fetches notification metadata"
            doReturn(Optional.of("Rich guy")).when(payinServiceClient).getSenderName(depositEventTransferId)
            doNothing().when(kafkaNotificationClient).sendNotification(any())

        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id && it.source.sourceType == AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT
                    }
            }

        and: "1. First the transfer is created"
            inOrder.verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id
                it.paymentReference == AUTO_TRANSFER_PAYMENT_REF
            }), any(UUID.class))

        and: "2. Then MISSING_PAYMENT_REQUEST self-service is created"
            inOrder.verify(selfServiceClient, times(1)).openSelfServiceCase(
                eq(transfer.id),
                eq(SelfServiceClient.Type.MISSING_PAYMENT_REQUEST),
                argThat({
                    it -> it.channelReferenceId == depositEvent.getChannel().getReferenceId()
                })
            )

        and: "3. Finally the transfer is funded"
            inOrder.verify(payinServiceClient, times(1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.sender.name == "Rich guy"
                it.notificationId == "self-service-balance-payment-request"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == "3456"
            }))
        then:
            noExceptionThrown()
    }

    def "Unhappy scenario - Create MISSING_PAYMENT_REQUEST self-service if no payment reference is found"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), payoutAccount.id)
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def payoutInfoResponse = aPayoutResponse(true)
            def saveTransferPurposeResponse = SaveTransferPurposeResult.builder().successful(true).build()
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and:
            def inOrder = inOrder(publicTransferClient, selfServiceClient, payinServiceClient)

        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "payment reference collection feature is enabled"
            doReturn(true).when(features).isEnabledForProfile(eq(IndiaReceiveOnlyProfileHandler.RECEIVE_INR_PAYMENT_REFERENCE_COLLECTION), eq(profileId))
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "quote + transfer is created successfully"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(argThat({ it.paymentReference == payoutInfoResponse.senderName }), any())

        and: "payout info response does not return a payment reference"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))

        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())

        and: "fetches notification metadata"
            doReturn(Optional.of("Rich guy")).when(payinServiceClient).getSenderName(depositEventTransferId)
            doNothing().when(kafkaNotificationClient).sendNotification(any())

        and: "populates the transfer purpose successfully"
            doReturn(Mono.just(saveTransferPurposeResponse)).when(verificationClient).updateTransferPurpose(argThat({ it.transfer.transferId = transfer.id }))

        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id && it.source.sourceType == AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT
                    }
            }

        and: "1. First the transfer is created"
            inOrder.verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id
                it.paymentReference == payoutInfoResponse.senderName
            }), any(UUID.class))

        and: "2. Then MISSING_PAYMENT_REQUEST self-service is created"
            inOrder.verify(selfServiceClient, times(1)).openSelfServiceCase(
                eq(transfer.id),
                eq(SelfServiceClient.Type.MISSING_PAYMENT_REQUEST),
                argThat({
                    it -> it.channelReferenceId == depositEvent.getChannel().getReferenceId()
                })
            )

        and: "3. Finally the transfer is not funded"
            inOrder.verify(payinServiceClient, times(0)).makePayment(any())

        and: "Transfer purpose is persisted"
            verify(verificationClient, times(1)).updateTransferPurpose(argThat({
                it.transfer.transferId == transfer.id
                it.transferPurposes[0].code == "P0801"
            }))

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.sender.name == "Rich guy"
                it.notificationId == "self-service-balance-payment-request"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == "3456"
            }))
        then:
            noExceptionThrown()
    }

    def "Unhappy scenario - Create transfer to an EmptyRecipient if there is an exception while fetching verified recipient from inr-orchestrator"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def emptyRecipient =
                AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).withCurrency(SiteCurrency.INR).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), emptyRecipient.id)
            def payoutInfoResponse = aPayoutResponse(true)
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes, profileId))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "no verified account exists for user"
            doThrow(HttpClientErrorException.class).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
        and: "empty recipient is created"
            doReturn(emptyRecipient).when(accountDetailsClient).createAccount(any())
        and: "Transfer is setup to empty recipient"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, emptyRecipient.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(any(), any())
        and: "payout info response is successful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
        and: "sends notification"
            doNothing().when(kafkaNotificationClient).sendNotification(any())

        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id && it.source.sourceType == AutoTransferCreatedEvent.SourceType.BALANCE_DEPOSIT_EVENT
                    }
            }

        and: "Empty recipient is created"
            verify(accountDetailsClient, times(1)).createAccount(argThat({
                it.active &&
                    it.currency == SiteCurrency.INR.getCode() &&
                    it.type == AccountDetailsType.Empty.name()
            }))

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == emptyRecipient.id
                it.paymentReference == "Sender someone"
            }), any(UUID.class))

            verify(payinServiceClient, times(1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy"
                it.notificationId == "borderless-money-received-inr"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == null
                it.payload.fee != null
                it.payload.money != null
                it.payload.moneyReceived != null
            }))

        then:
            noExceptionThrown()
    }

    def "Unhappy scenario - Processing task errors out if there is an error fetching payout info"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), payoutAccount.id)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "fetching payout info throws an exception"
            doThrow(HttpClientErrorException.class).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "AutoTransferCreated event is not sent"
            tkmsRegisteredMessagesCollector.getRegisteredMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED).size() == 0

        and: "Transfer is not created & funded"
            verify(publicTransferClient, never()).createTransfer(any(), any(UUID.class))
            verify(payinServiceClient, never()).makePayment(any())

        then:
            noExceptionThrown()
    }

    def "Happy scenario - Automatically create transfer to pay out on deposit events to receive-only accounts for high risk FATF sender country"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), SiteCurrency.INR.name(), payoutAccount.id)
            def payoutInfoResponse = aPayoutResponse(false, IndiaReceiveOnlyProfileHandler.SENDER_COUNTRY_HIGH_RISK_ERROR)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_DEPOSIT.name()))
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(5.0).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes, profileId))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "quote + transfer is created successfully"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(argThat({ it.paymentReference == AUTO_TRANSFER_PAYMENT_REF }), any())
        and: "payout info response is successful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
        and: "sends notification"
            doNothing().when(kafkaNotificationClient).sendNotification(any())
        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)

        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)

        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id &&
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

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id &&
                    it.quoteUuid == quote.id &&
                    it.userId == profile.userId &&
                    it.transferAttributes &&
                    it.transferAttributes*.type.contains("USER_CANCELLATION") &&
                    it.transferAttributes*.value.contains("FORBIDDEN") &&
                    it.transferAttributes*.type.contains("INITIATION_FLOW") &&
                    it.transferAttributes*.value.contains("RECEIVE_INR_TRANSFER")
            }), any(UUID.class))

            verify(payinServiceClient, times(1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy"
                it.notificationId == "borderless-money-received-inr"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == "3456"
                it.payload.fee != null
                it.payload.money != null
                it.payload.moneyReceived != null
            }))

        and: "self service is not opened"
            verify(selfServiceClient, never()).openSelfServiceCase(any(), any(), any())

        then:
            noExceptionThrown()
    }

    @Unroll
    def "Happy scenario - Creates transfer if deposit-event contains an allowed small amount and feature is enabled"() {
        given:
            def depositEvent = EventFactory.DepositEventBuilder.aDepositEvent()
                .withSourceAmount(new MoneyValue(BigDecimal.valueOf(amount), currency))
                .build()
            def profileId = depositEvent.profileId
            def profile = PersonalProfileTestBuilder.aPersonalProfile(profileId).ofIndianCustomer().build()
            def payoutAccount = AccountTestBuilder.anAccount(TestIdSequenceProvider.nextId).ofPrivateIndianRecipient().asDefault(true).build()
            def quote = aQuote(profile.id,
                new MoneyValue(depositEvent.target.getAmount().getValue(), depositEvent.target.getAmount().getCurrency()),
                new MoneyValue(BigDecimal.valueOf(99999), SiteCurrency.INR), 123.45)
            def transfer = aTransfer(quote.id, depositEvent.target.getAmount().getCurrency().name(), depositEvent.target.getAmount().getCurrency(), payoutAccount.id)
            def transferAttributes = Set.of(
                new TransferAttributeDto(type: TransferAttributeType.INITIATION_FLOW.name(),
                    value: TransferAttributeValue.BALANCE_INCOMING_DEPOSIT.name()))
            def depositEventTransferId = Long.parseLong(depositEvent.getChannel().getReferenceId(), 10)
            def payoutInfoResponse = aPayoutResponse(true)
            def amountLimitResponse = AmountLimitResponse.builder().minAmountLimit(amount).maxAmountLimit(7500.0).successful(true).build()
        and: "profile is receive_only"
            doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
            doReturn(profile).when(profileClient).getProfileById(profileId)
        and: "Topup transfer exists"
            doReturn(Optional.of(aTransferDto(transfer.id, RequestStateName.TRANSFERRED, transferAttributes))).when(transferClient).findById(any())
        and: "within amount limits"
            doReturn(Mono.just(amountLimitResponse)).when(inrOrchestratorClient).getAmountLimits(any())
        and: "verified account exists"
            doReturn(Mono.just(VerifiedAccountResponse.builder().successful(true).verifiedAccountId(payoutAccount.id).build())).when(inrOrchestratorClient).getVerifiedAccountForProfile(eq(profileId))
            doReturn(payoutAccount).when(accountDetailsClient).getAccount(eq(payoutAccount.id))
        and: "quote + transfer is created successfully"
            doReturn(quote).when(quoteClient).newQuoteWithRecipient(depositEvent.target.amount.currency, SiteCurrency.INR, depositEvent.target.amount.value, profile, payoutAccount.getId(), null, QuoteClient.ConfigurationOverrides.noOverrides())
            doReturn(transfer).when(publicTransferClient).createTransfer(argThat({ it.paymentReference == "Sender someone" }), any())
        and: "payout info response is successful"
            doReturn(Mono.just(payoutInfoResponse)).when(inrOrchestratorClient).getOpgspPayoutReportingInfoForTransfer(eq(depositEvent.getProfileId()), any(), eq(Long.parseLong(depositEvent.getChannel().getReferenceId())))
        and: "make payment for transfer"
            doReturn(Optional.of(Mock(PaymentAttemptResponse))).when(payinServiceClient).makePayment(any())
        and: "sends notification"
            doNothing().when(kafkaNotificationClient).sendNotification(any())
        and: "feature is enabled"
            doReturn(featureEnabled).when(features).assignForProfile(eq(ReceiveOnlyDepositTaskProcessor.FEE_CREDITS_FOR_FIRST_TRANSFER), eq(profileId))
            doReturn(featureEnabled).when(features).isEnabledForProfile(eq(ReceiveOnlyDepositTaskProcessor.FEE_CREDITS_FOR_FIRST_TRANSFER), eq(profileId))
        and: "discount is assigned"
            wireMockServer.stubFor(post(urlEqualTo("/v1/discounts"))
                .willReturn(okForContentType(APPLICATION_JSON_VALUE, '{ "status": "ACTIVE", "discountId": 1, "userId": 1, "discountType": "FEE_CREDIT", "eligibilityPolicyCriteria": { "expirationTimestamp" : 200000, "__typename":"FeeCredit" }, "eligibilityPolicyVersion": "FEE_CREDIT", "estimationPolicyCriteria": { "amount": 2.50 }, "estimationPolicyVersion": "FEE_CREDIT", "reason": "PLACEHOLDER", "stateId": "100_20000" }')))
        when: "On Deposit event"
            testKafkaEventSender.sendEvent(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent)
        and: "RECEIVE_ONLY_DEPOSIT task completes successfully"
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_DEPOSIT.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
        and: "AutoTransferCreated event is sent"
            await().atMost(Duration.of(10, ChronoUnit.SECONDS)).until {
                def messages = tkmsSentMessagesCollector.getSentJsonMessages(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, AutoTransferCreatedEvent.class)
                return messages.size() >= 1 &&
                    messages.stream().anyMatch {
                        it.profileId == profile.id &&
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

        and: "Transfer is created & funded"
            verify(publicTransferClient, times(1)).createTransfer(argThat({
                it.recipientId == payoutAccount.id &&
                    it.quoteUuid == quote.id &&
                    it.userId == profile.userId &&
                    it.transferAttributes &&
                    it.transferAttributes*.type.contains("USER_CANCELLATION") &&
                    it.transferAttributes*.value.contains("FORBIDDEN") &&
                    it.transferAttributes*.type.contains("INITIATION_FLOW") &&
                    it.transferAttributes*.value.contains("RECEIVE_INR_TRANSFER")
            }), any(UUID.class))

            verify(payinServiceClient, times(1)).makePayment(org.mockito.ArgumentMatchers.argThat { it?.transferId == transfer.id })

        and: "Deposit notification is sent"
            verify(kafkaNotificationClient, times(1)).sendNotification(argThat({
                it.payload.senderName == "Rich guy"
                it.notificationId == "borderless-money-received-inr"
                it.profileId == depositEvent.profileId
                it.payload.transferId == transfer.id
                it.payload.accountNoMasked == "3456"
                it.payload.fee != null
                it.payload.money != null
                it.payload.moneyReceived != null
            }))
        then:
            noExceptionThrown()
        where:
            currency         | amount | featureEnabled
            SiteCurrency.USD | 1      | true
            SiteCurrency.EUR | 1      | true
            SiteCurrency.GBP | 1      | true
            SiteCurrency.USD | 5      | true
            SiteCurrency.EUR | 5      | true
            SiteCurrency.GBP | 5      | true
            // existing permissible amounts
            SiteCurrency.USD | 5.01   | true
            SiteCurrency.USD | 5.01   | false
    }

    def aQuote(Long profileId, MoneyValue source, MoneyValue target, BigDecimal fee) {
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
            sourceValue: BigDecimal.valueOf(100),
            targetValue: BigDecimal.valueOf(1000),
            status: TransferStatus.INCOMING_PAYMENT_WAITING
        )
    }

    def static aPayoutResponse(Boolean successful, String message = null, String paymentReference = null) {
        PayoutInfoResponse.builder()
            .successful(successful)
            .message(message)
            .purpose("P0801")
            .senderCountry("usa")
            .senderName("Sender someone")
            .paymentReference(paymentReference)
            .build()
    }
}
