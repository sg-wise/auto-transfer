package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.transfer.PublicTransferClient
import com.transferwise.autotransfer.model.AutoTransferCreatedEvent
import com.transferwise.autotransfer.model.IndiaInPersonKycDeferredTopupSetupCommand
import com.transferwise.autotransfer.persistence.model.AutoTransfer
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository
import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.transferwise.publictransfer.api.PublicTransferDto
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import spock.lang.Specification

class IndiaInPersonKycDeferredTopupSetupTaskProcessorTest extends Specification {

    IndiaInPersonKycDeferredTopupSetupTaskProcessor processor

    Features features = Mock()
    ProfileClient profileClient = Mock()
    BalanceClient balanceClient = Mock()
    QuoteClient quoteClient = Mock()
    PublicTransferClient publicTransferClient = Mock()
    AutoTransferRepository autoTransferRepository = Mock()
    IKafkaHelper kafkaHelper = Mock()

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    static final Long PROFILE_ID = 12345L
    static final Long USER_ID = 67890L
    static final Long BALANCE_ID = 100L
    static final Long RECIPIENT_ID = 200L
    static final Long TRANSFER_ID = 300L
    static final String SOURCE_CURRENCY = "GBP"
    static final String TARGET_CURRENCY = "INR"
    static final BigDecimal TARGET_AMOUNT = new BigDecimal("50000.00")
    static final UUID END_TO_END_ID = UUID.randomUUID()
    static final String QUOTE_ID = UUID.randomUUID().toString()

    def setup() {
        processor = new IndiaInPersonKycDeferredTopupSetupTaskProcessor(
            features, profileClient, balanceClient, quoteClient,
            publicTransferClient, autoTransferRepository, kafkaHelper
        )
        processor.setRecipientResolveDelayMs(0)
    }

    def "returns DONE when india-offline-kyc feature is not assigned to profile"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def profile = buildProfile()
        when:
            def result = processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> false
            0 * autoTransferRepository._
            0 * balanceClient._
            0 * quoteClient._
            0 * publicTransferClient._
            0 * kafkaHelper._
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "returns DONE when auto_transfer record already exists for profile and flow type"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def profile = buildProfile()
        when:
            def result = processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, AutoTransfer.FlowType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP.name(), END_TO_END_ID.toString()) >> true
            0 * balanceClient._
            0 * quoteClient._
            0 * publicTransferClient._
            0 * kafkaHelper._
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "happy path: processes full flow when recipient is available from openBalance"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
        when:
            def result = processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, AutoTransfer.FlowType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP.name(), END_TO_END_ID.toString()) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            0 * balanceClient.getBalance(_, _)
            0 * balanceClient.accountByProfileId(_)
            1 * quoteClient.newQuoteWithTargetAmount(_, _, TARGET_AMOUNT, profile, RECIPIENT_ID, QuoteClient.QuoteType.REGULAR, _) >> quote
            1 * publicTransferClient.createTransfer({ it.recipientId == RECIPIENT_ID && it.quoteUuid == QUOTE_ID && it.userId == USER_ID }, END_TO_END_ID) >> transfer
            1 * autoTransferRepository.save({ AutoTransfer at ->
                at.profileId == PROFILE_ID &&
                at.flowType == AutoTransfer.FlowType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP.name() &&
                at.sourceEventType == AutoTransfer.SourceEventType.API_REQUEST.name() &&
                at.sourceEventId == END_TO_END_ID.toString() &&
                at.transferId == TRANSFER_ID
            }) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED, { AutoTransferCreatedEvent event ->
                event.profileId == PROFILE_ID &&
                event.source.sourceType == AutoTransferCreatedEvent.SourceType.API_REQUEST &&
                event.source.sourceMetadata.get("endToEndId") == END_TO_END_ID.toString() &&
                event.createdTransfer.id == TRANSFER_ID &&
                event.createdTransfer.quoteUuid == QUOTE_ID
            }, _)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "resolves recipient from getBalance retry when openBalance returns null recipientId"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balanceWithoutRecipient = buildBalance(null)
            def balanceWithRecipient = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
        when:
            def result = processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balanceWithoutRecipient

            // First getBalance attempt returns null recipientId, second returns it
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balanceWithoutRecipient)
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balanceWithRecipient)

            0 * balanceClient.accountByProfileId(_)
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, RECIPIENT_ID, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "falls back to accountByProfileId when getBalance retries exhaust without recipientId"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balanceWithoutRecipient = buildBalance(null)
            def accountResponse = Mock(AccountResponse) {
                getRecipientId() >> RECIPIENT_ID
            }
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
        when:
            def result = processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balanceWithoutRecipient

            // All 3 getBalance attempts return null recipientId
            3 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balanceWithoutRecipient)

            1 * balanceClient.accountByProfileId(PROFILE_ID) >> accountResponse
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, RECIPIENT_ID, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "throws IllegalStateException when recipient cannot be resolved from any source"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balanceWithoutRecipient = buildBalance(null)
            def profile = buildProfile()
            def accountResponse = Mock(AccountResponse) {
                getRecipientId() >> null
            }
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balanceWithoutRecipient
            3 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balanceWithoutRecipient)
            1 * balanceClient.accountByProfileId(PROFILE_ID) >> accountResponse
            thrown(IllegalStateException)
    }

    def "transfer is created with correct attributes and metadata"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
            def capturedCommand = null
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, END_TO_END_ID) >> { args ->
                capturedCommand = args[0]
                return transfer
            }
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _)
        and:
            capturedCommand.recipientId == RECIPIENT_ID
            capturedCommand.quoteUuid == QUOTE_ID
            capturedCommand.userId == USER_ID
            capturedCommand.transferAttributes.size() == 1
            capturedCommand.transferAttributes[0].type == "INITIATION_FLOW"
            capturedCommand.transferAttributes[0].value == "EXTERNAL_API"
            capturedCommand.transferMetadata.clientId == "auto-transfer"
    }

    def "event is published with deterministic eventId derived from endToEndId"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
            def expectedEventId = UUID.nameUUIDFromBytes(("auto-transfer-created-india-in-person-kyc-" + END_TO_END_ID).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(
                KafkaTopics.AUTO_TRANSFER_OUT_TRANSFER_CREATED,
                { AutoTransferCreatedEvent event ->
                    event.eventId == expectedEventId &&
                    event.profileId == PROFILE_ID &&
                    event.source.sourceType == AutoTransferCreatedEvent.SourceType.API_REQUEST &&
                    event.source.sourceMetadata == ["endToEndId": END_TO_END_ID.toString()] &&
                    event.createdTransfer.id == TRANSFER_ID &&
                    event.createdTransfer.quoteUuid == QUOTE_ID &&
                    event.createdTransfer.sourceCurrency == SOURCE_CURRENCY &&
                    event.createdTransfer.targetCurrency == TARGET_CURRENCY &&
                    event.createdTransfer.targetRecipientId == RECIPIENT_ID
                },
                expectedEventId
            )
    }

    def "openBalance is called with correct target currency and STANDARD balance type"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
            def capturedOpenBalanceCommand = null
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> { args ->
                capturedOpenBalanceCommand = args[1]
                return balance
            }
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _)
        and:
            capturedOpenBalanceCommand.currency == SiteCurrency.findByCode(TARGET_CURRENCY)
            capturedOpenBalanceCommand.type == BalanceTypeValue.STANDARD
    }

    def "throws exception when openBalance fails"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def profile = buildProfile()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> { throw new RuntimeException("Balance service unavailable") }
            0 * quoteClient._
            0 * publicTransferClient._
            thrown(RuntimeException)
    }

    def "throws exception when quote creation fails"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> { throw new RuntimeException("Quote service unavailable") }
            0 * publicTransferClient._
            0 * autoTransferRepository.save(_)
            0 * kafkaHelper._
            thrown(RuntimeException)
    }

    def "throws exception when transfer creation fails"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> { throw new RuntimeException("Transfer service unavailable") }
            0 * autoTransferRepository.save(_)
            0 * kafkaHelper._
            thrown(RuntimeException)
    }

    def "throws exception when auto_transfer record save fails — transfer already created"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> { throw new RuntimeException("DB constraint violation") }
            0 * kafkaHelper._
            thrown(RuntimeException)
    }

    def "throws exception when event publishing fails — record already saved"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _) >> { throw new RuntimeException("Kafka unavailable") }
            thrown(RuntimeException)
    }

    def "throws IllegalStateException when accountByProfileId returns null"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balanceWithoutRecipient = buildBalance(null)
            def profile = buildProfile()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balanceWithoutRecipient
            3 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balanceWithoutRecipient)
            1 * balanceClient.accountByProfileId(PROFILE_ID) >> null
            thrown(IllegalStateException)
    }

    def "resolves recipient when getBalance returns empty Optional during retry"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balanceWithoutRecipient = buildBalance(null)
            def balanceWithRecipient = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
        when:
            def result = processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balanceWithoutRecipient

            // First attempt: empty Optional, second attempt: has recipient
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.empty()
            1 * balanceClient.getBalance(PROFILE_ID, BALANCE_ID) >> Optional.of(balanceWithRecipient)

            0 * balanceClient.accountByProfileId(_)
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, RECIPIENT_ID, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "endToEndId is used as transfer idempotence UUID"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def savedAutoTransfer = AutoTransfer.builder().id(1L).build()
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, { UUID id -> id == END_TO_END_ID }) >> transfer
            1 * autoTransferRepository.save(_) >> savedAutoTransfer
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _)
    }

    def "auto_transfer record uses correct flow type and source event type"() {
        given:
            def command = buildCommand()
            def task = buildTask(command)
            def balance = buildBalance(RECIPIENT_ID)
            def profile = buildProfile()
            def quote = buildQuote()
            def transfer = buildTransfer()
            def capturedAutoTransfer = null
        when:
            processor.process(task)
        then:
            1 * profileClient.getProfileById(PROFILE_ID) >> profile
            1 * features.isEnabledForUser("india-offline-kyc", USER_ID) >> true
            1 * autoTransferRepository.existsByProfileIdAndFlowTypeAndSourceEventId(PROFILE_ID, _, _) >> false
            1 * balanceClient.openBalance(PROFILE_ID, _, _) >> balance
            1 * quoteClient.newQuoteWithTargetAmount(_, _, _, _, _, _, _) >> quote
            1 * publicTransferClient.createTransfer(_, _) >> transfer
            1 * autoTransferRepository.save(_) >> { args ->
                capturedAutoTransfer = args[0]
                return AutoTransfer.builder().id(1L).build()
            }
            1 * kafkaHelper.sendTransactionalJsonMessage(_, _, _)
        and:
            capturedAutoTransfer.flowType == AutoTransfer.FlowType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP.name()
            capturedAutoTransfer.sourceEventType == AutoTransfer.SourceEventType.API_REQUEST.name()
            capturedAutoTransfer.sourceEventId == END_TO_END_ID.toString()
            capturedAutoTransfer.profileId == PROFILE_ID
            capturedAutoTransfer.transferId == TRANSFER_ID
    }

    // --- Helper methods ---

    private IndiaInPersonKycDeferredTopupSetupCommand buildCommand() {
        return IndiaInPersonKycDeferredTopupSetupCommand.builder()
            .profileId(PROFILE_ID)
            .sourceCurrency(SOURCE_CURRENCY)
            .targetCurrency(TARGET_CURRENCY)
            .targetAmount(TARGET_AMOUNT)
            .endToEndId(END_TO_END_ID)
            .build()
    }

    private Task buildTask(IndiaInPersonKycDeferredTopupSetupCommand command) {
        return Mock(Task) {
            getData() >> jsonConverter.fromObject(command)
            getId() >> END_TO_END_ID
        }
    }

    private BalanceValue buildBalance(Long recipientId) {
        def balance = Mock(BalanceValue) {
            getId() >> BALANCE_ID
            getRecipientId() >> recipientId
        }
        return balance
    }

    private Profile buildProfile() {
        return Mock(Profile) {
            getUserId() >> USER_ID
            getId() >> PROFILE_ID
        }
    }

    private QuoteClient.QuoteResponse buildQuote() {
        def quote = new QuoteClient.QuoteResponse()
        quote.setId(QUOTE_ID)
        return quote
    }

    private PublicTransferDto buildTransfer() {
        return PublicTransferDto.builder()
            .id(TRANSFER_ID)
            .quoteUuid(QUOTE_ID)
            .sourceCurrency(SOURCE_CURRENCY)
            .targetCurrency(TARGET_CURRENCY)
            .targetAccount(RECIPIENT_ID)
            .sourceValue(BigDecimal.ZERO)
            .targetValue(TARGET_AMOUNT)
            .build()
    }
}
