package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.accountdetails.FakeAccountDetailsClient
import com.transferwise.autotransfer.client.approvedsender.ApprovedSenderClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.bss.BssClient
import com.transferwise.autotransfer.client.capability.CapabilityClient
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient
import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.client.helper.TestConstantsHelper
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.FakeQuoteClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.sepa.SepaClient
import com.transferwise.autotransfer.client.transfer.FakePublicTransferClient
import com.transferwise.autotransfer.client.transfer.PublicTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClientException
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.factory.DepositAccountFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.DoubleApprovalService
import com.transferwise.autotransfer.infrastructure.service.UserTagsService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule
import com.transferwise.autotransfer.infrastructure.watchdog.MetricsTemplate
import com.transferwise.autotransfer.model.BankTransactionAccountNumber
import com.transferwise.autotransfer.model.DepositIssueParams
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient
import com.transferwise.autotransfer.switchoff.AutoTransferSwitchOffContext
import com.transferwise.autotransfer.switchoff.GlobalSwitchOffService
import com.transferwise.common.domain.Country
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.deposit.api.vo.AccountSettlementType
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.kycp.client.v2.DeactivationClientV2
import com.transferwise.kycp.interfaces.DeactivationState
import com.transferwise.kycp.interfaces.DeactivationUserStateV2
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.DepositIssueFoundEvent
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.publictransfer.api.TransferCreationCommand
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.linkstate.interfaces.legacy.LegacyLinkType
import org.apache.commons.lang3.RandomStringUtils
import org.springframework.http.HttpHeaders
import org.springframework.web.reactive.function.client.WebClientResponseException
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import java.nio.charset.StandardCharsets
import java.sql.Timestamp

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.*
import static com.transferwise.autotransfer.integration.TestFixtures.TEST_RECIPIENT_ID
import static com.transferwise.fx.payment.SiteCurrency.*
import static com.transferwise.autotransfer.integration.TestFixtures.aTransfer


class DepositIssueTransferPipelineTest extends Specification {

    BalanceClient balanceClient
    AsyncTransferClient asyncTransferClient
    AsyncLinkingClient asyncLinkingClient
    INotificationServiceClient kafkaNotificationClient
    UserTagsService userTagsService
    DepositIssueTransferPipeline depositIssueTransferPipeline
    AsiaGatewayClient asiaGatewayClient
    GetExcessMoneyRefundRule getExcessMoneyRefundRule
    DepositAccountClient depositAccountClient
    BssClient bssClient
    ApprovedSenderClient approvedSenderClient
    DoubleApprovalService doubleApprovalService
    Features featureServiceClient
    GlobalSwitchOffService globalSwitchOffService
    DeactivationClientV2 deactivationClient
    CapabilityClient capabilityClient
    SepaClient sepaClient
    ProfileClient profileClient
    MetricsTemplate metricsTemplate
    ISystemOptionService systemOptionService

    def setup() {
        depositIssueTransferPipeline = new DepositIssueTransferPipeline()

        depositIssueTransferPipeline.quoteClient = new FakeQuoteClient()
        profileClient = Mock(ProfileClient)
        depositIssueTransferPipeline.profileClient = profileClient
        depositIssueTransferPipeline.accountDetailsClient = new FakeAccountDetailsClient()
        depositIssueTransferPipeline.publicTransferClient = new FakePublicTransferClient()

        balanceClient = Mock(BalanceClient.class)
        depositIssueTransferPipeline.balanceClient = balanceClient
        userTagsService = Mock(UserTagsService.class)
        depositIssueTransferPipeline.userTagsService = userTagsService

        asyncTransferClient = Mock(AsyncTransferClient.class)
        depositIssueTransferPipeline.asyncTransferClient = asyncTransferClient
        asyncLinkingClient = Mock(AsyncLinkingClient.class)
        depositIssueTransferPipeline.asyncLinkingClient = asyncLinkingClient
        kafkaNotificationClient = Mock(INotificationServiceClient.class)
        depositIssueTransferPipeline.kafkaNotificationClient = kafkaNotificationClient

        asiaGatewayClient = Mock(AsiaGatewayClient)
        depositIssueTransferPipeline.asiaGatewayClient = asiaGatewayClient
        getExcessMoneyRefundRule = Mock(GetExcessMoneyRefundRule)
        depositIssueTransferPipeline.getExcessMoneyRefundRule = getExcessMoneyRefundRule
        depositAccountClient = Mock(DepositAccountClient)
        depositIssueTransferPipeline.depositAccountClient = depositAccountClient
        bssClient = Mock(BssClient)
        depositIssueTransferPipeline.bssClient = bssClient
        approvedSenderClient = Mock(ApprovedSenderClient)
        depositIssueTransferPipeline.approvedSenderClient = approvedSenderClient
        doubleApprovalService = Mock(DoubleApprovalService)
        depositIssueTransferPipeline.doubleApprovalService = doubleApprovalService
        featureServiceClient = Mock(Features)
        depositIssueTransferPipeline.features = featureServiceClient
        globalSwitchOffService = Mock(GlobalSwitchOffService)
        depositIssueTransferPipeline.globalSwitchOffService = globalSwitchOffService
        sepaClient = Mock(SepaClient)
        depositIssueTransferPipeline.sepaclient = sepaClient
        metricsTemplate = Mock(MetricsTemplate)
        depositIssueTransferPipeline.metricsTemplate = metricsTemplate
        systemOptionService = Mock(ISystemOptionService)
        depositIssueTransferPipeline.systemOptionService = systemOptionService

        deactivationClient = Mock(DeactivationClientV2) {
            getUserStateV2(_) >> Mono.just(new DeactivationUserStateV2(
                123L,
                DeactivationState.ACTIVE,
                "decision",
                new Timestamp(new Date().time),
            ))
        }
        depositIssueTransferPipeline.deactivationClient = deactivationClient
        capabilityClient = Mock(CapabilityClient) {
            isCapabilityPermittedDepositToBalance(_) >> true
        }
        depositIssueTransferPipeline.capabilityClient = capabilityClient

        depositIssueTransferPipeline.profileClient.getProfileById(_) >> getPersonalProfile(Country.IN)
        globalSwitchOffService.isOff(_) >> false
    }

    private static final Actor testActor = new Actor.BackofficeActor(TEST_BACKOFFICE_UUID, TEST_REVIEWER_ID)
    private static final Actor testActorWithId1 = new Actor.BackofficeActor(TEST_BACKOFFICE_UUID, 1L)
    private static final Actor autoTransferActor = Actor.ServiceActor.create()

    private static Profile getPersonalProfile(Country country) {
        return PersonalProfile.builder()
            .id(TEST_PROFILE_ID)
            .userId(1L)
            .address(AddressFactory.anAddress(country))
            .email("jane.doe@example.com")
            .firstName("Jane")
            .lastName("Doe")
            .build()
    }

    def "auto refund amount to sender account when no balance account found"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
            doubleApprovalService.shouldRequireDoubleApproval(_) >> { args ->
                return DoubleApprovalResponse
                        .builder()
                        .required(false)
                        .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> true
            1 * bssClient.getCreditorAccountNumber(_ as Long) >> Optional.empty()
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, testActor, true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)

            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    @Unroll
    def "auto refund amount to sender account when no balance account found and require double approval"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, senderIdentificationMethod).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, actor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * doubleApprovalService.shouldRequireDoubleApproval(
                depositIssueFoundEvent.identifiedBy == SenderIdentificationMethod.MANUAL,
                depositIssueFoundEvent.bankTransactionId,
                TEST_TRANSFER_ID_11,
                LegacyLinkType.RECEIVE,
                actor
            ) >> { args ->
                DoubleApprovalResponse.builder()
                    .required(isDoubleApproval)
                    .remark(remarkPrefix)
                    .build()
            }

            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, expectedRemarkPrefix, actor, confirmLink)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)

            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
        where:
            isDoubleApproval | remarkPrefix    | expectedRemarkPrefix                                   | actor                                     | senderIdentificationMethod                         | confirmLink
            true             | "prefix String" | "prefix String - Deposit no order - refund"            | testActor                                 | SenderIdentificationMethod.MANUAL                  | false
            true             | ""              | "Double approval required - Deposit no order - refund" | testActor                                 | SenderIdentificationMethod.MANUAL                  | false
            false            | "prefix String" | "Deposit no order - refund"                            | testActor                                 | SenderIdentificationMethod.MANUAL                  | true
            false            | ""              | "Deposit no order - refund via ASA"                    | autoTransferActor    | SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT | true
    }

    def "auto credit amount using balance-level recipient from deposit account"() {
        given:
            def depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            def bankTransactionVirtualAccountId = new BankTransactionAccountNumber("VA-12345")
            def publicTransferClient = Mock(PublicTransferClient)
            depositIssueTransferPipeline.publicTransferClient = publicTransferClient
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> true
            1 * bssClient.getCreditorAccountNumber(depositIssueFoundEvent.bankTransactionId) >> Optional.of(bankTransactionVirtualAccountId)
            1 * depositAccountClient.getActiveDepositAccounts(TEST_PROFILE_ID, EUR, AccountSettlementType.BALANCE) >> [DepositAccountFactory.aDepositAccount(bankTransactionVirtualAccountId.value())]
            1 * balanceClient.getBalance(TEST_PROFILE_ID, TEST_DEPOSIT_ACCOUNT_BALANCE_ID) >> Optional.of(BalanceTestFactory.aBalanceValue(EUR))
            1 * depositIssueTransferPipeline.publicTransferClient.createTransfer(_ as TransferCreationCommand, _ as UUID) >> { args ->
                def command = args[0] as TransferCreationCommand
                assert command.recipientId == TEST_BALANCE_RECIPIENT_ID
                return aTransfer()
            }
    }

    def "auto credit amount using profile-level recipient from deposit account if feature flag is off"() {
        given:
            def depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            def publicTransferClient = Mock(PublicTransferClient)
            depositIssueTransferPipeline.publicTransferClient = publicTransferClient
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(depositIssueFoundEvent.bankTransactionId)
            0 * depositAccountClient.getActiveDepositAccounts(TEST_PROFILE_ID, EUR, AccountSettlementType.BALANCE)
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            0 * balanceClient.getBalance(TEST_PROFILE_ID, TEST_DEPOSIT_ACCOUNT_BALANCE_ID)
            1 * depositIssueTransferPipeline.publicTransferClient.createTransfer(_ as TransferCreationCommand, _ as UUID) >> { args ->
                def command = args[0] as TransferCreationCommand
                assert command.recipientId == TEST_RECIPIENT_ID
                return aTransfer()
            }
    }

    def "auto credit amount using profile-level recipient if currencies from deposit account and balance do not match"() {
        given:
            def depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            def bankTransactionVirtualAccountId = new BankTransactionAccountNumber("VA-12345")
            def publicTransferClient = Mock(PublicTransferClient)
            depositIssueTransferPipeline.publicTransferClient = publicTransferClient
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> true
            1 * bssClient.getCreditorAccountNumber(depositIssueFoundEvent.bankTransactionId) >> Optional.of(bankTransactionVirtualAccountId)
            1 * depositAccountClient.getActiveDepositAccounts(TEST_PROFILE_ID, EUR, AccountSettlementType.BALANCE) >> [DepositAccountFactory.aDepositAccount(bankTransactionVirtualAccountId.value())]
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            1 * balanceClient.getBalance(TEST_PROFILE_ID, TEST_DEPOSIT_ACCOUNT_BALANCE_ID) >> Optional.of(BalanceTestFactory.aBalanceValue(GBP))
            1 * depositIssueTransferPipeline.publicTransferClient.createTransfer(_ as TransferCreationCommand, _ as UUID) >> { args ->
                def command = args[0] as TransferCreationCommand
                assert command.recipientId == TEST_RECIPIENT_ID
                return aTransfer()
        }
    }

    def "auto credit amount using profile-level recipient if virtual account does not match to deposit account"() {
        given:
            def depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            def bankTransactionVirtualAccountId = new BankTransactionAccountNumber("VA-12345")
            def publicTransferClient = Mock(PublicTransferClient)
            depositIssueTransferPipeline.publicTransferClient = publicTransferClient
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> true
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            1 * bssClient.getCreditorAccountNumber(depositIssueFoundEvent.bankTransactionId) >> Optional.of(bankTransactionVirtualAccountId)
            1 * depositAccountClient.getActiveDepositAccounts(TEST_PROFILE_ID, EUR, AccountSettlementType.BALANCE) >> [DepositAccountFactory.aDepositAccount("VA_DIFFERENT")]
            1 * depositIssueTransferPipeline.publicTransferClient.createTransfer(_ as TransferCreationCommand, _ as UUID) >> { args ->
                def command = args[0] as TransferCreationCommand
                assert command.recipientId == TEST_RECIPIENT_ID
                return aTransfer()
            }
    }

    def "auto credit amount using profile-level recipient if deposit account returns empty list"() {
        given:
            def depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            def bankTransactionVirtualAccountId = new BankTransactionAccountNumber("VA-12345")
            def publicTransferClient = Mock(PublicTransferClient)
            depositIssueTransferPipeline.publicTransferClient = publicTransferClient
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> true
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            1 * bssClient.getCreditorAccountNumber(depositIssueFoundEvent.bankTransactionId) >> Optional.of(bankTransactionVirtualAccountId)
            1 * depositAccountClient.getActiveDepositAccounts(TEST_PROFILE_ID, EUR, AccountSettlementType.BALANCE) >> []
            1 * depositIssueTransferPipeline.publicTransferClient.createTransfer(_ as TransferCreationCommand, _ as UUID) >> { args ->
                def command = args[0] as TransferCreationCommand
                assert command.recipientId == TEST_RECIPIENT_ID
                return aTransfer()
            }
    }

    def "auto credit amount using profile-level bank transaction not found"() {
        given:
            def depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            def publicTransferClient = Mock(PublicTransferClient)
            depositIssueTransferPipeline.publicTransferClient = publicTransferClient
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> true
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            1 * bssClient.getCreditorAccountNumber(depositIssueFoundEvent.bankTransactionId) >> Optional.empty()
            0 * depositAccountClient.getActiveDepositAccounts(*_)
            1 * depositIssueTransferPipeline.publicTransferClient.createTransfer(_ as TransferCreationCommand, _ as UUID) >> { args ->
                def command = args[0] as TransferCreationCommand
                assert command.recipientId == TEST_RECIPIENT_ID
                return aTransfer()
            }
    }

    @Unroll
    def "auto refund amount to sender account when credit to balance for #currency is not allowed"(SiteCurrency currency) {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            depositIssueFoundEvent.currency = currency
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
            depositIssueTransferPipeline.features.isEnabledForProfile("jpy-depo-no-order-top-up", TEST_PROFILE_ID) >> false
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            0 * balanceClient.getActiveAccount(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, currency.name(), depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
        where:
            currency << [AED, BDT, BRL, CLP, CNY, CRC, EGP, GEL, HKD, IDR, INR, JPY, KES, LKR, MAD, MXN, MYR, NGN, NPR, PEN, PKR, RUB, THB, UAH, VND, ZAR]
    }

    def "auto refund amount to sender account when credit to balance for JPY above 1M is not allowed"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            depositIssueFoundEvent.currency = JPY
            depositIssueFoundEvent.amount = 1000001
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
            depositIssueTransferPipeline.features.isEnabledForProfile("jpy-depo-no-order-top-up", TEST_PROFILE_ID) >> true
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            0 * balanceClient.getActiveAccount(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, "JPY", depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "auto credit amount to balance account when balance account found"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, senderIdentificationMethod).build()
            depositIssueFoundEvent.setAmount(5.0) // the fee in mock quote response is 1.0
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, actor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * doubleApprovalService.shouldRequireDoubleApproval(
                depositIssueFoundEvent.identifiedBy == SenderIdentificationMethod.MANUAL,
                depositIssueFoundEvent.bankTransactionId,
                TEST_TRANSFER_ID_11,
                LegacyLinkType.RECEIVE,
                actor
            ) >> { args ->
                DoubleApprovalResponse.builder()
                    .required(isDoubleApproval)
                    .remark(remarkPrefix)
                    .build()
            }
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, expectedRemarkPrefix + depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, actor, !isDoubleApproval)
            0 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
        where:
            isDoubleApproval | remarkPrefix    | expectedRemarkPrefix          | actor                                   | senderIdentificationMethod
            true             | "prefix String" | "prefix String - "            | testActor                               | SenderIdentificationMethod.MANUAL
            true             | null            | "Double approval required - " | testActor                               | SenderIdentificationMethod.MANUAL
            true             | ""              | "Double approval required - " | testActor                               | SenderIdentificationMethod.MANUAL
            false            | "prefix String" | ""                            | autoTransferActor                      | SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT
    }

    def "auto refund amount to sender account when balance quote fee is higher than 20% of the amount"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            depositIssueFoundEvent.setAmount(4.9) // the fee in mock quote response is 1.0
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "Refund only attempted for non transitive exceptions"(boolean isTransitiveException, WebClientResponseException transferClientException) {
        given:
            def profile = getPersonalProfile(Country.GB)
            profileClient.getProfileById(_ as Long) >> profile

            deactivationClient.getUserStateV2(profile.getId()) >> false
            capabilityClient.isCapabilityPermittedDepositToBalance(profile) >> true
            balanceClient.getActiveAccount(profile.getId()) >> Optional.of(AccountFactory.aAccountResponse())
            featureServiceClient.assignForProfile(DepositIssueTransferPipeline.SKIP_EXISTING_BALANCE_CHECK, profile.getId())

            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)

            def publicTransferClient = Mock(PublicTransferClient)
            depositIssueTransferPipeline.publicTransferClient = publicTransferClient

            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(
                DepositIssueType.DEPOSIT_NO_ORDER,
                SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT
            ).build()
            depositIssueFoundEvent.setAmount(100.0)
            depositIssueFoundEvent.setIsAutoRefundable(true)
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            def ex = thrown(Exception)
            ex.getMessage() == (isTransitiveException
                ? 'org.springframework.web.reactive.function.client.WebClientResponseException$GatewayTimeout: 504 504 Internal error'
                : 'An error occurred')

            (isTransitiveException ? 1 : 2) * publicTransferClient.createTransfer(_ as TransferCreationCommand, _ as UUID)
                >> { throw new TransferClientException(transferClientException) }
                >> { throw new RuntimeException('An error occurred') }
        where:
            isTransitiveException | transferClientException
            false                 | WebClientResponseException.create(400, 'Bad request', HttpHeaders.EMPTY, new byte[]{}, StandardCharsets.UTF_8)
            true                  | WebClientResponseException.create(504, '504 Internal error', HttpHeaders.EMPTY, new byte[]{}, StandardCharsets.UTF_8)
    }

    def "balanceRecipientId is passed to quote when topup and not passed otherwise"() {
        given:
            def balanceRecipient = AccountFactory.aAccountResponse()
            depositIssueTransferPipeline.quoteClient = Mock(QuoteClient)
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(balanceRecipient)
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * depositIssueTransferPipeline.quoteClient.newQuoteWithRecipient(EUR, EUR, _, _, balanceRecipient.recipientId, QuoteClient.QuoteType.REGULAR, QuoteClient.ConfigurationOverrides.noOverrides()) >> { throw new RuntimeException('balance quote failure') }
            1 * depositIssueTransferPipeline.quoteClient.newQuoteWithRecipient(EUR, EUR, _, _, null, QuoteClient.QuoteType.OPS, QuoteClient.ConfigurationOverrides.noOverrides()) >> { throw new RuntimeException('ops quote failure') }
            def e = thrown(RuntimeException)
            e.message == 'ops quote failure'
    }

    def "auto refund amount to sender account when balance account found but event is for a batch transfer"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.B_REF_MISMATCH, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).withCreateApprovedSender(createApprovedSender).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BREF_REFUND_REMARK, testActor, true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
            asaCalls * approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, TEST_REVIEWER_ID, TEST_BACKOFFICE_UUID) >> true

        where:
            createApprovedSender | asaCalls
            null                 | 0
            false                | 0
            true                 | 1
    }

    def "approvedSenderClient saves null reviewer ID and backoffice ID when actor is a service"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder
                .aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT)
                .withCreateApprovedSender(true)
                .build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, autoTransferActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, null, null)
    }

    def "raise exception when transfer request is manual and no reviewer"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, null)
        then:
            thrown RuntimeException
    }

    def "raise exception when transfer request is manual and problem with user tag"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
            userTagsService.hasUserAnyProblematicLossTag(_ as Long) >> true
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            thrown RuntimeException
    }

    def "auto refund amount to sender account when balance account found for manual request"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().withCreateApprovedSender(createApprovedSender).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            userTagsService.hasUserAnyProblematicLossTag(_ as Long) >> false
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, testActor, true)
            0 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)

            asaCalls * approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, TEST_REVIEWER_ID, TEST_BACKOFFICE_UUID) >> true

        where:
            createApprovedSender | asaCalls
            null                 | 0
            false                | 0
            true                 | 1
    }

    def "auto refund amount to sender account when no balance account found and event is for batch"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.B_REF_MISMATCH, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).withCreateApprovedSender(createApprovedSender).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BREF_REFUND_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
            asaCalls * approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, 1L, TEST_BACKOFFICE_UUID) >> true

        where:
            createApprovedSender | asaCalls
            null                 | 0
            false                | 0
            true                 | 1
    }

    def "auto refund works for random deposits"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder
                .aDepositIssueFoundEvent(DepositIssueType.RANDOM_DEPOSIT, SenderIdentificationMethod.NOT_APPLICABLE)
                .withCreateApprovedSender(true)
                .build()

            sepaClient.isAutomaticReturn(_ as Long) >> true
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, autoTransferActor)
        then:
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK + depositIssueTransferPipeline.VIA_RANDOM_DEPO_REMARK_SEPA, autoTransferActor, true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
    }

    def "autolink ASA based request with remark"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK + depositIssueTransferPipeline.VIA_ASA_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
    }

    def "only for BRL the targetCcy is USD when bankAccountId is not Pagamentos entity, otherwise source"() {
        expect:
            depositIssueTransferPipeline.getTargetCurrency(currency, 1212L) == (currency == SiteCurrency.BRL ? SiteCurrency.USD : currency)
        where:
            currency << SiteCurrency.values()
    }

    def "targetCcy for BRL is source when bankAccountId is Pagamentos entity"() {
        expect:
            depositIssueTransferPipeline.getTargetCurrency(currency, 1335L) == currency
        where:
            currency << SiteCurrency.values()
    }

    def "forced refund for Singaporean customers with balance but without excess account"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * getExcessMoneyRefundRule.hasApplicableRule(_ as Profile, Country.SG) >> true
            1 * asiaGatewayClient.getExcessMoneyAccount(_ as Long) >> null
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)    }

    def "topup for Singaporean customers with balance and excess account"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            getExcessMoneyRefundRule.hasApplicableRule(_ as Profile, Country.SG) >> true
            asiaGatewayClient.getExcessMoneyAccount(_ as Long) >> Mock(ExcessMoneyAccountModel)
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
            0 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "topup for JPY customers with balance account is valid for amounts < 1M, profile is japan, and currency is JPY"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            depositIssueFoundEvent.currency = JPY
            depositIssueFoundEvent.amount = 1000000
            depositIssueTransferPipeline.features.isEnabledForProfile("jpy-depo-no-order-top-up", TEST_PROFILE_ID) >> true
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
            AccountResponse response = new AccountResponse([
                id         : 112233L,
                profileId  : TEST_PROFILE_ID,
                active     : true,
                eligible   : true,
                recipientId: TEST_RECIPIENT_ID,
                balances   : Arrays.asList(AccountFactory.aBalanceWithBankDetailsValue(JPY))
            ])

            balanceClient.getActiveAccount(_ as Long) >> Optional.of(response)
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * depositIssueTransferPipeline.profileClient.getProfileById(_) >> getPersonalProfile(Country.JP)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'JPY', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, testActor, true)
            0 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "topup for JPY customers with balance account should not work if profile address is not in Japan"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            depositIssueFoundEvent.currency = JPY
            depositIssueTransferPipeline.features.isEnabledForProfile("jpy-depo-no-order-top-up", TEST_PROFILE_ID) >> true
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            0 * balanceClient.getActiveAccount(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, "JPY", depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, createActor(1L, TEST_BACKOFFICE_UUID), true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "money is added to balance if balance in currency is not present and if feature flag is enabled"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().withCreateApprovedSender(true).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponseWithoutBalances())
            featureServiceClient.assignForProfile(DepositIssueTransferPipeline.SKIP_EXISTING_BALANCE_CHECK, TEST_PROFILE_ID) >> true
            userTagsService.hasUserAnyProblematicLossTag(_ as Long) >> false
            approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, TEST_REVIEWER_ID, TEST_BACKOFFICE_UUID) >> true
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, testActor, true)
            0 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_DEPO_NO_ORDER_BALANCE
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "deposit is refunded if no balance in currency and if feature flag is not enabled"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEventNoOrderManual().withCreateApprovedSender(true).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponseWithoutBalances())
            featureServiceClient.assignForProfile(DepositIssueTransferPipeline.SKIP_EXISTING_BALANCE_CHECK, TEST_PROFILE_ID) >> false
            userTagsService.hasUserAnyProblematicLossTag(_ as Long) >> false
            approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, TEST_REVIEWER_ID, TEST_BACKOFFICE_UUID) >> true
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, testActor, true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
    }

    def "create a balance topup with ignoring fees when linked as a loss refund"() {
        given:
            deactivationClient.getUserStateV2(_) >> new DeactivationUserStateV2(
                123L,
                DeactivationState.DEACTIVATED,
                "decision",
                new Timestamp(new Date().time),
            )
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder
                .aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.MANUAL).build()
            DepositIssueParams params = DepositIssueParams.from(depositIssueFoundEvent)
            params.setLinkAsLossRefund(true)

            depositIssueTransferPipeline.quoteClient = Mock(QuoteClient)

        when:
            depositIssueTransferPipeline.process(params, 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            1 * depositIssueTransferPipeline.quoteClient.newQuoteWithRecipient(_, _, _, _, _, QuoteClient.QuoteType.OPS, _)
                >> new QuoteClient.QuoteResponse(
                id: RandomStringUtils.randomNumeric(10).toLong(),
                paymentOptions: [
                    new QuoteClient.PaymentOptionResponse(
                        payIn: "BANK_TRANSFER",
                        fee: new QuoteClient.FeeResponse(BigDecimal.ZERO))
                ])
            1 * kafkaNotificationClient.sendNotification({ it.notificationId == "admin-depo-no-order-balance" })
            1 * doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR',
                depositIssueFoundEvent.amount, "Deposit no order - topup", testActor, true)
    }

    def "balance fallback creates a balance topup"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.BALANCE_FALLBACK, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).withCreateApprovedSender(createApprovedSender).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            depositAccountClient.hasActiveBalanceDetails(_ as Long, _ as SiteCurrency) >> true
            bssClient.getReference(_ as Long) >> Optional.of("HELLOWORLD")
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, "Deposit no order - topup - BALANCE_FALLBACK", testActor, true)
            0 * kafkaNotificationClient.sendNotification(_)
            asaCalls * approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, TEST_REVIEWER_ID, TEST_BACKOFFICE_UUID) >> true

        where:
            createApprovedSender | asaCalls
            null                 | 0
            false                | 0
            true                 | 1
    }

    def "d ref top up creates a balance topup"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.D_REF_TOP_UP, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            depositAccountClient.hasActiveBalanceDetails(_ as Long, _ as SiteCurrency) >> true
            bssClient.getReference(_ as Long) >> Optional.of("HELLOWORLD")
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, "D Ref topup", testActor, true)
            0 * kafkaNotificationClient.sendNotification(_)
            0 * approvedSenderClient.saveApprovedSender(depositIssueFoundEvent.bankTransactionId, TEST_TRANSFER_ID_11, TEST_RECIPIENT_ID, TEST_BACKOFFICE_UUID)
    }

    def "balance fallback does not create a balance topup when balance details not found"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.BALANCE_FALLBACK, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            depositAccountClient.hasActiveBalanceDetails(_ as Long, _ as SiteCurrency) >> false
            depositIssueTransferPipeline.systemOptionService.getOptionAsSet(_, _) >> Collections.emptySet()
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            0 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, DepositIssueTransferPipeline.BALANCE_TOPUP_REMARK, testActor,  true)
            0 * kafkaNotificationClient.sendNotification(_)
    }

    def "balance fallback create refund when balance details not found and feature is enabled"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder
                .aDepositIssueFoundEvent(DepositIssueType.BALANCE_FALLBACK, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
                .withIsAutoRefundable(true)
                .build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            depositAccountClient.hasActiveBalanceDetails(_ as Long, _ as SiteCurrency) >> false
            depositIssueTransferPipeline.features.assignForProfile("balance-check-should-trigger-refund", TEST_PROFILE_ID) >> true
            depositIssueTransferPipeline.systemOptionService.getOptionAsSet(_, _) >> Set.of("EUR")
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            0 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.BALANCE_TOPUP_REMARK, testActor, true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == "admin-no-payment-refund"
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "balance fallback should not refund if user is deactivated"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.BALANCE_FALLBACK, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            depositIssueFoundEvent.setIsAutoRefundable(false)
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActorWithId1)
        then:
            deactivationClient.getUserStateV2(_) >> Mono.just(new DeactivationUserStateV2(
                123L,
                DeactivationState.DEACTIVATED,
                "decision",
                new Timestamp(new Date().time),
                false,
                null
            ))
            0 * getExcessMoneyRefundRule.hasApplicableRule(_)
            0 * asyncLinkingClient.publishCreateLinksCommand(_)
            0 * asyncTransferClient.publishCancelInitiatedEvent(_)
            0 * kafkaNotificationClient.sendNotification(_)    }


    def "balance fallback should refund if user is deactivated and auto refundable eligibility is true"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder
                .aDepositIssueFoundEvent(
                    DepositIssueType.BALANCE_FALLBACK,
                    SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT
                ).build()
            depositIssueFoundEvent.setIsAutoRefundable(true)
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
            depositIssueTransferPipeline.systemOptionService.getOptionAsSet(_, _) >> Set.of("GBP")
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            deactivationClient.getUserStateV2(_) >> Mono.just(new DeactivationUserStateV2(
                123L,
                DeactivationState.DEACTIVATED,
                "decision",
                new Timestamp(new Date().time),
                false,
                null
            ))
            0 * getExcessMoneyRefundRule.hasApplicableRule(_)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, "Deposit no order - refund - BALANCE_FALLBACK", testActor,  true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "silent fail for the 5th retry"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 5L, autoTransferActor)
        then:
            0 * getExcessMoneyRefundRule.hasApplicableRule(_ as Profile, _)
    }

    def "should skip processing if global switch off"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            globalSwitchOffService.isOff(_) >> false
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 5L, autoTransferActor)
        then:
            0 * getExcessMoneyRefundRule.hasApplicableRule(_ as Profile, _)
            0 * depositIssueTransferPipeline.profileClient.getProfileById(_)
            0 * kafkaNotificationClient.sendNotification(_)    }

    def "should refund if user is deactivated"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            deactivationClient.getUserStateV2(_) >> Mono.just(new DeactivationUserStateV2(
                123L,
                DeactivationState.DEACTIVATED,
                "decision",
                new Timestamp(new Date().time),
                false,
                null
            ))

            0 * getExcessMoneyRefundRule.hasApplicableRule(_)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, testActor, true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)    }

    def "should refund if profile has disabled credit to balance capability"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            capabilityClient.isCapabilityPermittedDepositToBalance(_) >> false
            0 * getExcessMoneyRefundRule.hasApplicableRule(_)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, testActor, true)
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
    }

    def "should throw error when no balance account found"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.empty()
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
        when:
            depositIssueTransferPipeline.eligibleBalanceRecipientForAutoTransfer(DepositIssueParams.from(depositIssueFoundEvent))
        then:
            thrown BalanceTopupNotPossibleException
    }

    def "should throw error when profile is deactivated"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
        when:
            depositIssueTransferPipeline.eligibleBalanceRecipientForAutoTransfer(DepositIssueParams.from(depositIssueFoundEvent))
        then:
            deactivationClient.getUserStateV2(_ as Long) >> Mono.just(new DeactivationUserStateV2(
                123L,
                DeactivationState.DEACTIVATED,
                "decision",
                new Timestamp(new Date().time),
                false,
                null
            ))
            def e = thrown(BalanceTopupNotPossibleException)
            e.message == "User #1is not active"
    }

    def "should throw error when global switch off is turned on"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
        when:
            depositIssueTransferPipeline.eligibleBalanceRecipientForAutoTransfer(DepositIssueParams.from(depositIssueFoundEvent))
        then:
            globalSwitchOffService.isOff(_ as AutoTransferSwitchOffContext) >> true
            def e = thrown(BalanceTopupNotPossibleException)
            e.message == "Global switch off"
    }

    def "should throw error when Deposit to balance is not permitted"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
        when:
            depositIssueTransferPipeline.eligibleBalanceRecipientForAutoTransfer(DepositIssueParams.from(depositIssueFoundEvent))
        then:
            capabilityClient.isCapabilityPermittedDepositToBalance(_ as Profile) >> false
            def e = thrown(BalanceTopupNotPossibleException)
            e.message == "Deposit to balance capability is disabled for user #1 and profile #1000"
    }

    def "should throw error when excess money condition is applicable"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
        when:
            depositIssueTransferPipeline.eligibleBalanceRecipientForAutoTransfer(DepositIssueParams.from(depositIssueFoundEvent))
        then:
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
            1 * getExcessMoneyRefundRule.hasApplicableRule(_ as Profile, _) >> true
            asiaGatewayClient.getExcessMoneyAccount(_ as Long) >> null
            def e = thrown(BalanceTopupNotPossibleException)
            e.message == "no active balance for this profile and currency"
    }

    def "should not throw error when all condition satisfied"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            1 * balanceClient.getActiveAccount(_ as Long) >> Optional.of(AccountFactory.aAccountResponse())
            1 * featureServiceClient.isEnabledForProfile(DepositIssueTransferPipeline.DEPO_NO_ORDER_GROUP_TOP_UP, _) >> false
            0 * bssClient.getCreditorAccountNumber(_ as Long)
        when:
            depositIssueTransferPipeline.eligibleBalanceRecipientForAutoTransfer(DepositIssueParams.from(depositIssueFoundEvent))
        then:
            noExceptionThrown()
    }

    def "should refund directly to customer account when shouldRefundDirectly is true"() {
        given:
            DepositIssueFoundEvent depositIssueFoundEvent = EventFactory.DepositIssueFoundEventBuilder.aDepositIssueFoundEvent(DepositIssueType.DEPOSIT_NO_ORDER, SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT).build()
            depositIssueFoundEvent.setShouldRefundDirectly(true)
            balanceClient.getActiveAccount(_ as Long) >> accountResponse
            doubleApprovalService.shouldRequireDoubleApproval(_, _, _, _, _) >> { args ->
                return DoubleApprovalResponse.builder()
                    .required(false)
                    .build()
            }
        when:
            depositIssueTransferPipeline.process(DepositIssueParams.from(depositIssueFoundEvent), 0L, testActor)
        then:
            1 * asyncTransferClient.publishCancelInitiatedEvent(TEST_TRANSFER_ID_11, depositIssueTransferPipeline.ACTOR)
            1 * asyncLinkingClient.publishCreateLinksCommand(TEST_TRANSFER_ID_11, depositIssueFoundEvent.bankTransactionId, 'EUR', depositIssueFoundEvent.amount, depositIssueTransferPipeline.REFUND_TRANSFER_REMARK, testActor, true)
            1 * kafkaNotificationClient.sendNotification({
                it.notificationId == depositIssueTransferPipeline.ADMIN_NO_PAYMENT_REFUND
                it.profileId == TestConstantsHelper.TEST_PROFILE_ID
                it.id
                it.userId == 1L
                it.payload.transfer.source.currency == TEST_SOURCE_CURRENCY
                it.payload.transfer.source.amount == TEST_SOURCE_AMOUNT
                it.payload.transfer.target.currency == TEST_TARGET_CURRENCY
                it.payload.transfer.target.amount == TEST_TARGET_AMOUNT
            } as CreateMessageCommand)
        where:
            accountResponse << [Optional.of(AccountFactory.aAccountResponse()), Optional.empty()]
    }

    private static Actor createActor(Long actorId, String actorName) {
        return new Actor.BackofficeActor(actorName, actorId)
    }
}
