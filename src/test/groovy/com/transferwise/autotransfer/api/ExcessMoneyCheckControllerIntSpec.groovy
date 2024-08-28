package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.config.SingaporeDynamicLimitAmountProvider
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyLong
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.never
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class ExcessMoneyCheckControllerIntSpec extends BaseControllerSpec {

    def "manual excess money check endpoint processes deposit event for actors with correct roles"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            doReturn(TestFixtures.aPersonalProfile()).when(profileClient).getProfileById(eq(depositEvent.getProfileId()))
        expect:
            webTestClient.post()
                .uri("/excess-money/manual/check/excessmoney").bodyValue(depositEvent)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_EXCESS_MONEY_VIEW))
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyCheckPipeline, times(1)).process(any(), any(), anyLong(), anyLong())
    }

    def "excess money transfer endpoint schedules transfer task for actors with correct roles"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").bodyValue(new ExcessMoneyAccountModel(
                    userProfileId: 200L,
                    recipientId: 22L))
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyTransferService, times(1)).scheduleExcessMoneyTransferTask(any(), any())
    }

    def "excess money transfer endpoint schedules transfer task for incoming request from authorised service"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").bodyValue(new ExcessMoneyAccountModel(
                userProfileId: 200L,
                recipientId: 22L))
                .headers(spiffeAuthMocking.headersFor(Services.ASIA_GATEWAY).rest())
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyTransferService, times(1)).scheduleExcessMoneyTransferTask(any(), any())
    }

    def "excess money transfer endpoint does not schedule transfer task for incoming request from un-authorised service"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").bodyValue(new ExcessMoneyAccountModel(
                userProfileId: 200L,
                recipientId: 22L))
                .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
            verify(excessMoneyTransferService, never()).scheduleExcessMoneyTransferTask(any(), any())
    }

    def "excess money money-held endpoint returns higher limit and excess money correctly"() {
        given:
            def profileId = 200L
            Profile profile = PersonalProfileTestBuilder
                .aPersonalProfile(profileId)
                .withCountryIso2Code("SG")
                .withCountryIso3Code("SGP")
                .build()
            BalancesQuery query = BalancesQuery.builder()
                .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            SiteCurrency sgd = SiteCurrency.SGD
            MoneyValue sgdInvestedAmount = new MoneyValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD)
            BalanceValue sgdInvestedBalance = new BalanceValue()
            sgdInvestedBalance.setCurrency(sgd)
            sgdInvestedBalance.setAmount(sgdInvestedAmount)
            sgdInvestedBalance.setInvestmentState("INVESTED")
            SiteCurrency hkd = SiteCurrency.HKD
            MoneyValue hkdNonInvestedAmount = new MoneyValue(BigDecimal.valueOf(21000), SiteCurrency.HKD)
            BalanceValue hkdNonIvestedBalance = new BalanceValue()
            hkdNonIvestedBalance.setCurrency(hkd)
            hkdNonIvestedBalance.setAmount(hkdNonInvestedAmount)
            hkdNonIvestedBalance.setInvestmentState("NOT_INVESTED")
            List<BalanceValue> valueList = List.of(sgdInvestedBalance, hkdNonIvestedBalance)
            doReturn(true).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
        expect:
            // assumes rate is 1:1
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeldInCash=true")
                .headers(spiffeAuthMocking.headersFor(Services.NOTIFICATION_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("{\"moneyHeldInCash\":{\"value\":21000.0,\"currency\":\"SGD\"},\"limitAmount\":{\"value\":20000,\"currency\":\"SGD\"}}")
    }

    def "excess money money-held endpoint returns empty response when limit is not applicable"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("US")
            .withCountryIso3Code("USA")
            .build()
        BalancesQuery query = BalancesQuery.builder()
            .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .build()
        SiteCurrency sgd = SiteCurrency.SGD
        MoneyValue sgdInvestedAmount = new MoneyValue(BigDecimal.valueOf(25000L), SiteCurrency.SGD)
        BalanceValue sgdInvestedBalance = new BalanceValue()
        sgdInvestedBalance.setCurrency(sgd)
        sgdInvestedBalance.setAmount(sgdInvestedAmount)
        sgdInvestedBalance.setInvestmentState("INVESTED")
        SiteCurrency hkd = SiteCurrency.HKD
        MoneyValue hkdNonInvestedAmount = new MoneyValue(BigDecimal.valueOf(8000), SiteCurrency.HKD)
        BalanceValue hkdNonIvestedBalance = new BalanceValue()
        hkdNonIvestedBalance.setCurrency(hkd)
        hkdNonIvestedBalance.setAmount(hkdNonInvestedAmount)
        hkdNonIvestedBalance.setInvestmentState("NOT_INVESTED")
        List<BalanceValue> valueList = List.of(sgdInvestedBalance, hkdNonIvestedBalance)
        doReturn(true).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
        doReturn(profile).when(profileClient).getProfileById(profileId)
        doReturn(valueList).when(balanceClient).getProfileBalances(profileId, query)
        expect:
            // assumes rate is 1:1
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeldInCash=true")
                .headers(spiffeAuthMocking.headersFor(Services.NOTIFICATION_SERVICE).rest())
                .exchange()
                .expectStatus().isNoContent()
    }

    def "excess money money-held endpoint returns limit correctly"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("SG")
            .withCountryIso3Code("SGP")
            .build()
        doReturn(profile).when(profileClient).getProfileById(profileId)
        doReturn(false).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeldInCash=false")
                .headers(spiffeAuthMocking.headersFor(Services.NOTIFICATION_SERVICE).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("{\"moneyHeldInCash\":null,\"limitAmount\":{\"value\":5000,\"currency\":\"SGD\"}}")
    }

    def "excess money money-held endpoint returns no content when no limit is applicable"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("US")
            .withCountryIso3Code("USA")
            .build()
        doReturn(profile).when(profileClient).getProfileById(profileId)
        doReturn(true).when(featureServiceClient).assignForProfile(SingaporeDynamicLimitAmountProvider.INCREASE_LIMITS_FEATURE, profileId)
        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeld=true")
                .headers(spiffeAuthMocking.headersFor(Services.NOTIFICATION_SERVICE).rest())
                .exchange()
                .expectStatus().isNoContent()
    }
}
