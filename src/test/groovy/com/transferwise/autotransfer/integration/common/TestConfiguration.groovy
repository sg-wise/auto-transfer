package com.transferwise.autotransfer.integration.common

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.common.ConsoleNotifier
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import com.github.tomakehurst.wiremock.extension.responsetemplating.ResponseTemplateTransformer
import com.github.tomakehurst.wiremock.extension.responsetemplating.TemplateEngine
import com.transferwise.apiauthorization.spring.test.authorization.TestAuthorizationService
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.approvedsender.ApprovedSenderClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.bss.BssClient
import com.transferwise.autotransfer.client.depositaccount.DepositAccountClient
import com.transferwise.autotransfer.client.feature.FeatureGateway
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
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline
import com.transferwise.autotransfer.infrastructure.service.*
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.infrastructure.service.common.RateService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CreateBalanceReservation
import com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRecordService
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService
import com.transferwise.autotransfer.infrastructure.service.limits.SingaporeLimitProvider
import com.transferwise.autotransfer.persistence.repository.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRepository
import com.transferwise.autotransfer.persistence.repository.HoldLimitBreachRepository
import com.transferwise.autotransfer.service.messaging.notification.SlackNotificationService
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.deliveryestimator.api.client.DeliveryEstimatorClient
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.inrorchestrator.client.InrOrchestratorClient
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.kycp.client.v2.DeactivationClientV2
import com.transferwise.tasks.TasksProperties
import com.transferwise.tasks.dao.ITaskDaoDataSerializer
import com.transferwise.tasks.test.ITestTasksService
import com.transferwise.tasks.test.TestTasksService
import com.transferwise.tasks.test.dao.ITestTaskDao
import com.transferwise.tasks.test.dao.PostgresTestTaskDao
import com.transferwise.transfer.client.v3.TransferServiceClientV3
import com.wise.service.task.client.TaskServiceClient
import ee.tw.rate.core.SimpleRateClient
import ee.tw.ss.transfer.TransferSelfServiceClient
import groovy.util.logging.Slf4j
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.context.annotation.Profile
import org.springframework.test.util.AopTestUtils

import javax.sql.DataSource

import static org.mockito.Mockito.mock
import static org.mockito.Mockito.spy

@Slf4j
@Configuration
@Profile("integration")
class TestConfiguration {

    @Bean
    @Primary
    TestAuthorizationService testAuthorizationService() {
        return new TestAuthorizationService()
    }

    @Bean
    @Primary
    ITestTasksService testTasksService() {
        return new TestTasksService()
    }

    @Bean(destroyMethod = "stop")
    @ConditionalOnMissingBean
    WireMockServer wireMockServer(@Value('${wiremock.server.port}') int wireMockPort) {
        WireMockConfiguration config = WireMockConfiguration.wireMockConfig()
            .notifier(new ConsoleNotifier(true))
            .extensions(new ResponseTemplateTransformer(TemplateEngine.defaultTemplateEngine(), true, null, null))
            .port(wireMockPort)

        WireMockServer wireMockServer = new WireMockServer(config)
        wireMockServer.start()
        return wireMockServer
    }

    @Bean
    @Primary
    AccountDetailsClient accountDetailsClient() {
        return mock(AccountDetailsClient.class)
    }

    @Bean
    @Primary
    AsiaGatewayClient asiaGatewayClient() {
        return mock(AsiaGatewayClient.class)
    }

    @Bean
    @Primary
    @Qualifier("non-cached")
    BalanceClient mockBalanceClient() {
        return mock(BalanceClient.class)
    }

    @Bean
    BalanceService balanceService() {
        return new BalanceService(mockBalanceClient(), rateService())
    }

    @Bean
    @Primary
    BssClient bssClient() {
        return mock(BssClient.class)
    }

    @Bean
    @Primary
    DepositAccountClient mockDepositAccountClient() {
        return mock(DepositAccountClient.class)
    }

    @Bean
    @Primary
    IdentityClient identityClient() {
        return mock(IdentityClient.class)
    }

    @Bean
    @Primary
    NinjasClient ninjasClient() {
        return mock(NinjasClient.class)
    }

    @Bean
    @Primary
    INotificationServiceClient notificationServiceClient() {
        return mock(INotificationServiceClient.class)
    }

    @Bean
    @Primary
    PayinServiceClient payinServiceClient() {
        return mock(PayinServiceClient.class)
    }

    @Bean
    @Primary
    @Qualifier("non-cached")
    ProfileClient profileClient() {
        return mock(ProfileClient.class)
    }

    @Bean
    ProfileService profileService() {
        return new ProfileService(profileClient())
    }

    @Bean
    @Primary
    QuoteClient quoteClient() {
        return mock(QuoteClient.class)
    }

    @Bean
    SimpleRateClient mockRateClient() {
        return new FakeSimpleRateClient()
    }

    @Bean
    RateService rateService() {
        return new RateService(mockRateClient())
    }

    @Bean
    @Primary
    PublicTransferClient publicTransferClient() {
        return mock(PublicTransferClient.class)
    }

    @Bean
    @Primary
    TaskServiceClient mockTaskServiceClient() {
        return mock(TaskServiceClient.class)
    }

    @Bean
    @Primary
    TransferClient transferClient() {
        return mock(TransferClient.class)
    }

    @Bean
    @Primary
    @Qualifier("mockFeatureGateway")
    Features mockFeatureGateway() {
        return mock(FeatureGateway);
    }

    @Bean
    @Primary
    @Qualifier("mockFeatureServiceClient")
    FeatureServiceClient mockFeatureServiceClient() {
        return mock(FeatureServiceClient.class);
    }

    @Bean
    @Primary
    TransferServiceClientV3 transferClientV3() {
        return mock(TransferServiceClientV3.class);
    }

    @Bean
    @Primary
    SelfServiceClient selfServiceClient() {
        return mock(SelfServiceClient.class)
    }

    @Bean
    @Primary
    TransferSelfServiceClient transferSelfServiceClient() {
        return mock(TransferSelfServiceClient.class)
    }

    @Bean("testInrOrchestratorClient")
    @Primary
    InrOrchestratorClient inrOrchestratorClient() {
        return mock(InrOrchestratorClient.class)
    }

    @Bean
    @Primary
    PayoutCoordinatorClient payoutCoordinatorClient() {
        return mock(PayoutCoordinatorClient.class)
    }

    @Bean
    @Primary
    JapanVerificationServiceClientV2 japanVerificationServiceClientSpy() {
        return mock(JapanVerificationServiceClientV2)
    }

    @Bean
    SlackNotificationService slackNotificationService() {
        return mock(SlackNotificationService)
    }

    @Bean
    ITestTaskDao postgresTestTaskDao(DataSource dataSource, TasksProperties tasksProperties, ITaskDaoDataSerializer taskDaoDataSerializer) {
        return new PostgresTestTaskDao(dataSource, tasksProperties, taskDaoDataSerializer)
    }

    @Bean
    @Primary
    ApprovedSenderClient approvedSenderClient() {
        return mock(ApprovedSenderClient.class)
    }

    @Bean
    @Primary
    ISystemOptionService systemOptionServiceSpy() {
        return spy(ISystemOptionService.class)
    }

    @Bean
    @Primary
    DeactivationClientV2 deactivationClienV2Test() {
        return mock(DeactivationClientV2.class)
    }

    @Bean
    @Primary
    InternalVerificationClient verificationClient() {
        return mock(InternalVerificationClient.class)
    }

    @Bean
    @Primary
    DeliveryEstimatorClient mockDeliveryEstimatorClient() {
        return mock(DeliveryEstimatorClient.class)
    }

    @Bean
    @Primary
    MCADeactivationLogService mockMCADeactivationLogService() {
        return mock(MCADeactivationLogService.class)
    }

    @Bean
    @Primary
    SingaporeLimitProvider mockSingaporeLimitProvider() {
        return mock(SingaporeLimitProvider.class)
    }

    @Bean
    @Primary
    GetExcessMoneyRefundRule mockGetExcessMoneyRefundRule(SingaporeLimitProvider singaporeLimitProvider, Features features) {
        var excessMoneyLimitRules = Set.of(
            ExcessMoneyMockRules.defaultTestRuleForJapan,
            ExcessMoneyMockRules.defaultTestRuleForMalaysia,
            ExcessMoneyMockRules.getDefaultTestRuleForSingapore(singaporeLimitProvider))

        return new GetExcessMoneyRefundRule(features, excessMoneyLimitRules)
    }

    @Bean
    @Primary
    GetExcessMoney mockGetExcessMoney(Features features) {
        return spy(new GetExcessMoney(
            profileService(),
            balanceService(),
            rateService(),
            mockGetExcessMoneyRefundRule(null, features))
        )
    }

    @Bean
    @Primary
    BalanceLimitService mockBalanceLimitService(MCADeactivationService mcaDeactivationService,
                                                NotificationHandlerService notificationHandlerService,
                                                MCADeactivationLogService mcaDeactivationLogService,
                                                GetExcessMoney getExcessMoney) {
        return spy(new BalanceLimitService(profileClient(),
            mockBalanceClient(),
            mcaDeactivationService,
            notificationHandlerService,
            notificationServiceClient(),
            mcaDeactivationLogService,
            getExcessMoney)
        )
    }

    @Bean
    @Primary
    DepositIssueTransferPipeline mockDepositIssueTransferPipeline() {
        return spy(DepositIssueTransferPipeline.class)
    }

    @Bean
    @Primary
    ExcessMoneyCheckPipeline mockExcessMoneyCheckPipeline() {
        return spy(ExcessMoneyCheckPipeline.class)
    }

    @Bean
    @Primary
    CreateBalanceReservation mockCreateBalanceReservation() {
        return mock(CreateBalanceReservation.class)
    }

    @Bean
    @Primary
    HoldLimitBreachRecordService mockHoldLimitBreachTaskRecordService(HoldLimitBreachRepository repository) {
        return new HoldLimitBreachRecordService(repository)
    }

    @Bean
    @Primary
    ExcessMoneyTransferService mockExcessMoneyTransferService() {
        return spy(ExcessMoneyTransferService.class)
    }

    @Bean
    @Primary
    AutoTransferService autoTransferServiceSpy(AutoTransferService service) {
        return spy((AutoTransferService) AopTestUtils.getTargetObject(service))
    }

    @Bean
    @Primary
    InternalMmRuleExecutorClient InternalMmRuleExecutorClientSpy() {
        return mock(InternalMmRuleExecutorClient.class)
    }

    @Bean
    @Primary
    JpyLadUnusedFundsTrackingRecordService jpyLadUnusedFundsTrackingRecordService(JpyLadUnusedFundsTrackingRepository repository) {
        return new JpyLadUnusedFundsTrackingRecordService(repository);
    }
}
