package com.transferwise.autotransfer.integration.common

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.approvedsender.ApprovedSenderClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.bss.BssClient
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient
import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.client.identity.IdentityClient
import com.transferwise.autotransfer.client.mmruleexecutor.InternalMmRuleExecutorClient
import com.transferwise.autotransfer.client.ninjas.NinjasClient
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.payin.PayinServiceClient
import com.transferwise.autotransfer.client.payoutcoordinator.PayoutCoordinatorClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.autotransfer.client.rate.FakeSimpleRateClient
import com.transferwise.autotransfer.client.selfservice.SelfServiceClient
import com.transferwise.autotransfer.client.transfer.PublicTransferClient
import com.transferwise.autotransfer.client.transfer.TransferClient
import com.transferwise.autotransfer.client.verification.InternalVerificationClient
import com.transferwise.autotransfer.config.GetMoneyHeld
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline
import com.transferwise.autotransfer.infrastructure.service.AutoTransferService
import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService
import com.transferwise.autotransfer.infrastructure.service.HoldLimitExcessMoneyEligibilityService
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationLogService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule
import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit
import com.transferwise.autotransfer.infrastructure.service.grouplimit.MoveGroupExcessFunds
import com.transferwise.autotransfer.infrastructure.service.grouplimit.ProfileGroupExcessFunds
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.*
import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsReminderService
import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService
import com.transferwise.autotransfer.infrastructure.service.limits.SingaporeLimitProvider
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository
import com.transferwise.autotransfer.persistence.repository.HoldLimitBreachRepository
import com.transferwise.autotransfer.persistence.repository.NotificationLogRepository
import com.transferwise.autotransfer.persistence.repository.ProfileReceiveOnlyAccountRepository
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository
import com.transferwise.autotransfer.persistence.repository.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRepository
import com.transferwise.autotransfer.switchoff.condition.bankaccount.BankAccountMatchesConditionParameters
import com.transferwise.apiauthorization.spring.test.authorization.TestAuthorizationService
import com.transferwise.autotransfer.switchoff.condition.currency.SourceCurrencyMatchesConditionParameters
import com.transferwise.autotransfer.switchoff.condition.profileId.ProfileIdMatchesConditionParameters
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.common.baseutils.transactionsmanagement.ITransactionsHelper
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.inrorchestrator.client.InrOrchestratorClient
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.kafka.tkms.test.ITkmsRegisteredMessagesCollector
import com.transferwise.kafka.tkms.test.ITkmsSentMessagesCollector
import com.transferwise.kycp.client.v2.DeactivationClientV2
import com.transferwise.switchoff.condition.ConditionData
import com.transferwise.switchoff.domain.Actor
import com.transferwise.switchoff.domain.CreateSwitchOffRequest
import com.transferwise.switchoff.service.SwitchOffService
import com.transferwise.tasks.test.ITestTasksService
import com.transferwise.transfer.client.v3.TransferServiceClientV3
import com.transferwise.transfer.client.v3.operations.StateOperations
import com.transferwise.transfer.client.v3.operations.TransferOperations
import com.wise.kafka.processor.test.WkpTestService
import com.wise.service.task.client.TaskServiceClient
import ee.tw.ss.transfer.TransferSelfServiceClient
import groovy.transform.TypeChecked
import groovy.util.logging.Slf4j
import org.awaitility.Awaitility
import org.junit.Rule
import org.mockito.Mockito
import org.mockito.junit.MockitoJUnit
import org.mockito.junit.MockitoRule
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import spock.lang.Specification

import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.mock

@Slf4j
@TypeChecked
@IntegrationTest
class BaseIntegrationSpec extends Specification {

    @Rule
    MockitoRule mockitoRule = MockitoJUnit.rule()

    @Autowired
    WireMockServer wireMockServer

    @Autowired
    TestAuthorizationService testAuthorizationService

    @Autowired
    ITransactionsHelper transactionsHelper

    @Autowired
    ITestTasksService testTasksService

    @Autowired
    TestTaskHelper testTaskHelper

    @Autowired
    TestKafkaEventSender testKafkaEventSender

    @Autowired
    ITkmsSentMessagesCollector tkmsSentMessagesCollector

    @Autowired
    ITkmsRegisteredMessagesCollector tkmsRegisteredMessagesCollector

    @Autowired
    AccountDetailsClient accountDetailsClient

    @Autowired
    AsiaGatewayClient asiaGatewayClient

    @Autowired
    BalanceClient balanceClient

    @Autowired
    BssClient bssClient

    @Autowired
    DepositAccountClient depositAccountClient

    @Autowired
    @Qualifier("mockFeatureGateway")
    Features features

    @Autowired
    IdentityClient identityClient

    @Autowired
    NinjasClient ninjasClient

    @Autowired
    INotificationServiceClient notificationServiceClient

    @Autowired
    PayinServiceClient payinServiceClient

    @Autowired
    ProfileClient profileClient

    @Autowired
    QuoteClient quoteClient

    @Autowired
    PublicTransferClient publicTransferClient

    @Autowired
    TransferClient transferClient

    @Autowired
    FakeSimpleRateClient rateClient

    @Autowired
    SelfServiceClient selfServiceClient

    @Autowired
    InrOrchestratorClient inrOrchestratorClient

    @Autowired
    PayoutCoordinatorClient payoutCoordinatorClient

    @Autowired
    JapanVerificationServiceClientV2 japanVerificationServiceClientSpy

    @Autowired
    ApprovedSenderClient approvedSenderClient

    @Autowired
    ISystemOptionService systemOptionServiceSpy

    @Autowired
    INotificationServiceClient kafkaNotificationClient

    @Autowired
    SwitchOffService switchOffService

    @Autowired
    DeactivationClientV2 deactivationClient

    @Autowired
    TaskServiceClient taskServiceClient

    @Autowired
    AutoTransferRepository autoTransferRepository

    @Autowired
    NotificationLogRepository notificationLogRepository

    @Autowired
    HoldLimitBreachRepository holdLimitBreachRepository

    @Autowired
    InternalVerificationClient verificationClient

    @Autowired
    BalanceLimitService balanceLimitService

    @Autowired
    DepositIssueTransferPipeline depositIssueTransferPipeline

    @Autowired
    ExcessMoneyCheckPipeline excessMoneyCheckPipeline

    @Autowired
    StartHoldLimitRemediation startHoldLimitRemediation

    @Autowired
    CompleteHoldLimitRemediation completeHoldLimitRemediation

    @Autowired
    HoldLimitReservationRelease holdLimitReservationRelease

    @Autowired
    ManualHoldLimitRemediationComplete manualHoldLimitRemediationComplete

    @Autowired
    CreateBalanceReservation createBalanceReservation

    @Autowired
    HoldLimitExcessMoneyEligibilityService holdLimitExcessMoneyEligibilityService

    @Autowired
    CreateTransferFromBalanceReservation createTransferFromBalanceReservation

    @Autowired
    HoldLimitBreachService holdLimitBreachService

    @Autowired
    HoldLimitBreachRecordService holdLimitBreachRecordService

    @Autowired
    ExcessMoneyTransferService excessMoneyTransferService

    @Autowired
    GetExcessMoney getExcessMoney

    @Autowired
    GetMoneyHeld getMoneyHeld

    @Autowired
    GetExcessMoneyRefundRule getExcessMoneyRefundRule

    @Autowired
    AutoTransferService autoTransferService

    @Autowired
    TransferServiceClientV3 transferServiceClientV3

    @Autowired
    TransferSelfServiceClient transferSelfServiceClient

    @Autowired
    ProfileReceiveOnlyAccountRepository profileReceiveOnlyAccountRepository

    @Autowired
    SingaporeLimitProvider singaporeLimitProvider

    @Autowired
    MCADeactivationLogService mcaDeactivationLogService

    @Autowired
    WkpTestService wkpTestService

    @Autowired
    InternalMmRuleExecutorClient mmRuleExecutorClient

    @Autowired
    GetGroupLimit getGroupLimit

    @Autowired
    MoveGroupExcessFunds moveGroupExcessFunds

    @Autowired
    ProfileGroupExcessFunds profileGroupExcessFunds

    @Autowired
    JpyDefaultHoldingLimitTrackingActivityRepository jpyDefaultHoldingLimitTrackingActivityRepository

    @Autowired
    JpyLadUnusedFundsTrackingRepository jpyLadUnusedFundsTrackingRepository

    @Autowired
    JpyLadUnusedFundsTrackingRecordService jpyLadUnusedFundsTrackingRecordService

    @Autowired
    JpyLadUnusedFundsReminderService jpyLadUnusedFundsReminderService


    TransferOperations transferOperations

    StateOperations stateOperations

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

    static {
        Awaitility.setDefaultPollInterval(5, TimeUnit.MILLISECONDS)
        Awaitility.setDefaultTimeout(30, TimeUnit.SECONDS)
        Awaitility.pollInSameThread()
    }

    def setup() {
        transferOperations = mock(TransferOperations.class)
        stateOperations = mock(StateOperations.class)
        doReturn(transferOperations).when(transferServiceClientV3).transfers()
        doReturn(stateOperations).when(transferServiceClientV3).states()

        def sourceCurrencyMatches = ConditionData.builder()
            .type("SOURCE_CURRENCY_MATCHES")
            .parameters(new SourceCurrencyMatchesConditionParameters(Set.of("SGD", "USD")))
            .build()

        def bankAccountIdMatches = ConditionData.builder()
            .type("BANK_ACCOUNT_ID_MATCHES")
            .parameters(new BankAccountMatchesConditionParameters(Set.of(123L, 456L)))
            .build()

        def profileIdMatches =  ConditionData.builder()
            .type("PROFILE_ID_MATCHES")
            .parameters(new ProfileIdMatchesConditionParameters(Set.of(1000L, 1001L)))
            .build()

        def createSwitchOffRequestWithoutProfileId = CreateSwitchOffRequest.builder()
            .comment("Test switch")
            .conditions(List.of(sourceCurrencyMatches, bankAccountIdMatches))
            .build()

        def createProfileSwitchOffRequest = CreateSwitchOffRequest.builder()
            .comment("Profile Test switch")
            .conditions(List.of(profileIdMatches))
            .build()

        Actor actor = new Actor(Actor.ActorType.UNKNOWN, "PrincipalName")
        switchOffService.create(createSwitchOffRequestWithoutProfileId, actor)
        switchOffService.create(createProfileSwitchOffRequest, actor)
        tkmsRegisteredMessagesCollector.clear()
        tkmsSentMessagesCollector.clear()
        profileReceiveOnlyAccountRepository.deleteAll()
        testTaskHelper.resetTasks()
        wkpTestService.clear()
        jpyDefaultHoldingLimitTrackingActivityRepository.deleteAll()
    }

    def cleanup() {
        tkmsRegisteredMessagesCollector.clear()
        tkmsSentMessagesCollector.clear()
        wireMockServer.resetAll()
        ClockHolder.setClock(Clock.systemDefaultZone())
        Mockito.reset(
            accountDetailsClient,
            asiaGatewayClient,
            balanceClient,
            bssClient,
            depositAccountClient,
            identityClient,
            ninjasClient,
            notificationServiceClient,
            payinServiceClient,
            profileClient,
            quoteClient,
            publicTransferClient,
            transferClient,
            japanVerificationServiceClientSpy,
            selfServiceClient,
            inrOrchestratorClient,
            systemOptionServiceSpy,
            kafkaNotificationClient,
            verificationClient,
            balanceLimitService,
            depositIssueTransferPipeline,
            excessMoneyTransferService,
            transferServiceClientV3,
            transferSelfServiceClient,
            features,
            mmRuleExecutorClient,
            taskServiceClient
        )
        rateClient.cleanup()
        autoTransferRepository.deleteAll()
        notificationLogRepository.deleteAll()
        jpyDefaultHoldingLimitTrackingActivityRepository.deleteAll()
        holdLimitBreachRepository.deleteAll()
        jpyLadUnusedFundsTrackingRepository.deleteAll()
        testTaskHelper.resetTasks()
        wkpTestService.clear()
        testTasksService.reset()
        testAuthorizationService.reset()
    }

    def setClock(int day, int month, int year, int hour, int minute, ZoneId zone) {
        ClockHolder.setClock(Clock.fixed(LocalDateTime.of(year, month, day, hour, minute, 00).atZone(zone).toInstant(), zone))
    }
}
