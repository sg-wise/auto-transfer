package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.infrastructure.pipeline.RecurringExcessMoneyCheckPipeline
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.tasks.PipelineTaskScheduledRetryException
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.japan.balances.interfaces.BalanceLimitExcess
import com.transferwise.profile.interfaces.PersonalProfile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue
import org.mockito.ArgumentCaptor
import org.springframework.beans.factory.annotation.Autowired
import reactor.core.publisher.Mono

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

import static com.transferwise.autotransfer.client.helper.TestConstantsHelper.TEST_RECIPIENT_ID
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.*

class RecurringExcessMoneyCheckIntegrationTest extends BaseIntegrationSpec {

    @Autowired
    RecurringExcessMoneyCheckPipeline pipeline

    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def "Verify full pipeline for a deposit event when balanceLimitId does not exist"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
            def creationTime = Instant.parse("2021-02-19T10:01:00Z")
            Instant now = Instant.parse("2021-02-20T10:00:00Z")
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
        and:
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0)
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.JPY, 2.0)
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.GBP, 0.1)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.JPY, 10)

            doReturn(aJapaneseProfile(profileId)).when(profileClient).getProfileById(eq(profileId))
            doReturn(true).when(features).isEnabledForProfile(eq("jpn_profiles_with_type1_balance_limit"), eq(profileId))
            doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(profileId)
            doReturn(aExcessMoneyRefundAccount(profileId)).when(asiaGatewayClient).getExcessMoneyAccount(profileId)
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        when:
            pipeline.process(profileId, depositCurrency, creationTime, UUID.randomUUID(), 0L, null)
        then:
            ArgumentCaptor<CreateMessageCommand> argument = ArgumentCaptor.forClass(CreateMessageCommand.class);
            verify(notificationServiceClient, times(1)).sendNotification(argument.capture())
            CreateMessageCommand command = argument.getValue();
            assert command.getNotificationId() == "balance-limit-exceed-add-recipient"
            Map<String, Object> expectedEmailPayload = [
                excessAmount        : [amount: 10002, currency: "JPY"],
                country             : "JP",
                reminderDays        : 2,
                allowanceAmount     : [amount: 1000000, currency: "JPY"],
                externalAccountSetup: true,
                expiryDate          : "2021-03-21T19:01:00+09:00"]
            assert command.getPayload() == expectedEmailPayload
        and:
            thrown(PipelineTaskScheduledRetryException)
    }

    def "Verify full pipeline for a deposit event when balanceLimitId exists but is still active i.e. continue checking"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
            def creationTime = Instant.parse("2021-02-19T10:01:00Z")
            Instant now = Instant.parse("2021-02-20T10:00:00Z")
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
            def balanceLimitExcessId = 123L
        and:
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0)
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.JPY, 2.0)
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.GBP, 0.1)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.JPY, 10)

            doReturn(aJapaneseProfile(profileId)).when(profileClient).getProfileById(eq(profileId))
            doReturn(true).when(features).isEnabledForProfile(eq("jpn_profiles_with_type1_balance_limit"), eq(profileId))
            doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClient).getActiveAccount(profileId)
            doReturn(aExcessMoneyRefundAccount(profileId)).when(asiaGatewayClient).getExcessMoneyAccount(profileId)
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
            doReturn(Mono.just(BalanceLimitExcess.builder().build())).when(japanVerificationServiceClientSpy).getBalanceLimitExcess(profileId, balanceLimitExcessId)
        when:
            pipeline.process(profileId, depositCurrency, creationTime, UUID.randomUUID(), 0L, balanceLimitExcessId)
        then:
            ArgumentCaptor<CreateMessageCommand> argument = ArgumentCaptor.forClass(CreateMessageCommand.class);
            verify(notificationServiceClient, times(1)).sendNotification(argument.capture())
            CreateMessageCommand command = argument.getValue();
            assert command.getNotificationId() == "balance-limit-exceed-add-recipient"
            Map<String, Object> expectedEmailPayload = [
                excessAmount        : [amount: 10002, currency: "JPY"],
                country             : "JP",
                reminderDays        : 2,
                allowanceAmount     : [amount: 1000000, currency: "JPY"],
                externalAccountSetup: true,
                expiryDate          : "2021-03-21T19:01:00+09:00"]
            assert command.getPayload() == expectedEmailPayload
        and:
            thrown(PipelineTaskScheduledRetryException)
    }

    def "Verify full pipeline for a deposit event when balanceLimitId exists but is already stopped i.e. stop checking"() {
        given:
            def profileId = 10L
            def depositCurrency = SiteCurrency.GBP
            def creationTime = Instant.parse("2021-02-19T10:01:00Z")
            Instant now = Instant.parse("2021-02-20T10:00:00Z")
            ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
            def balanceLimitExcessId = 123L
        and:
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0)
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.JPY, 2.0)
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.GBP, 0.1)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.JPY, 10)

            doReturn(aJapaneseProfile(profileId)).when(profileClient).getProfileById(eq(profileId))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
            doReturn(Mono.just(BalanceLimitExcess.builder().excessStoppedAt(ZonedDateTime.now()).build())).when(japanVerificationServiceClientSpy).getBalanceLimitExcess(profileId, balanceLimitExcessId)
        when:
            pipeline.process(profileId, depositCurrency, creationTime, UUID.randomUUID(), 0L, balanceLimitExcessId)
        then:
            noExceptionThrown()
    }

//	def "Verify full pipeline for an account that's over the threshold beyond the buffer period" () {
//		given:
//			def depositEvent = EventFactory.aDepositEvent()
//			depositEvent.setCreationTime(Instant.parse("2021-01-21T09:59:00Z"))
//			Instant now = Instant.parse("2021-02-20T10:00:00Z")
//			ClockHolder.setClock(Clock.fixed(now, ZoneId.of("Asia/Tokyo")))
//		and:
//			doReturn(aJapaneseProfile(depositEvent.getProfileId())).when(profileClientSpy).getProfileById(eq(depositEvent.getProfileId()))
//			doReturn(true).when(featureServiceClientMock).isEnabledForProfile(eq("jpn_profiles_with_type1_balance_limit"), eq(depositEvent.getProfileId()))
//			doReturn(Optional.of(aExcessBalanceAccountResponse())).when(balanceClientSpy).getActiveAccount(depositEvent.getProfileId())
//			doReturn(new ImmutableSimpleRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.JPY), eq(SiteCurrency.JPY))
//			doReturn(new ImmutableSimpleRate(SiteCurrency.AUD, SiteCurrency.JPY, 2.0, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.AUD), eq(SiteCurrency.JPY))
//			doReturn(new ImmutableSimpleRate(SiteCurrency.JPY, SiteCurrency.GBP, 0.1, 0)).when(simpleRateClientSpy).getRate(eq(SiteCurrency.JPY), eq(SiteCurrency.GBP))
//			doReturn(aExcessMoneyRefundAccount(depositEvent.profileId)).when(asiaGatewayClientSpy).getExcessMoneyAccount(depositEvent.getProfileId())
//			doReturn(Mono.empty()).when(japanVerificationServiceClientV2).stopBalanceLimitExcessesForProfile(depositEvent.getProfileId())
//		when:
//			pipeline.process(depositEvent, UUID.randomUUID(), 0L)
//		and:
//			verify(tasksService, times(1)).addTask(argThat{arg -> arg.data == depositEvent && arg.runAfterTime == now.atZone(ZoneId.of("Asia/Tokyo")) && arg.type == TaskType.EXCESS_MONEY_TRANSFER.name()})
//		and:
//			verify(notificationServiceSQSClient, times(0)).createMessage(argThat{arg -> arg.notificationId == "balance-limit-exceed-add-recipient"})
//		then:
//			noExceptionThrown()
//	}

    def aJapaneseProfile(profileId) {
        PersonalProfile.builder()
            .id(profileId)
            .userId(1L)
            .address(AddressFactory.aJapaneseAddress())
            .email("jane.doe@example.com")
            .firstName("Jane")
            .lastName("Doe")
            .build();
    }

    def aExcessBalanceAccountResponse() {
        AccountResponse.builder()
            .balances([
                new BalanceWithBankDetailsValue(amount: new MoneyValue(BigDecimal.valueOf(900_000), SiteCurrency.JPY)),
                new BalanceWithBankDetailsValue(amount: new MoneyValue(BigDecimal.valueOf(50_000.6), SiteCurrency.AUD))
            ])
            .build()
    }

    def balanceValuesListResponse() {
        [
            BalanceHelper.makeBalanceValue(BigDecimal.valueOf(900_000), SiteCurrency.JPY, true, true),
            BalanceHelper.makeBalanceValue(BigDecimal.valueOf(50_000.6), SiteCurrency.AUD, true, true)
        ]
    }

    def aExcessMoneyRefundAccount(profileId) {
        new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: TEST_RECIPIENT_ID)
    }
}
