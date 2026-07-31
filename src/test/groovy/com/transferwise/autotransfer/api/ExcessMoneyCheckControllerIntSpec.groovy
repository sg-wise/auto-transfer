package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.integration.common.PersonalProfileTestBuilder
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.query.GetAvailableFundsQuery
import com.wise.balance.interfaces.response.AvailableFundsResponse
import com.wise.balance.interfaces.vo.BalanceTypeValue
import com.wise.balance.interfaces.vo.InvestmentStateValue
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.OwnershipValue
import com.wise.balance.interfaces.vo.v4.BalanceValue

import java.time.Instant

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.*

class ExcessMoneyCheckControllerIntSpec extends BaseControllerSpec {

    def "manual excess money check endpoint processes excessMoneyCheckCommand for actors with correct roles"() {
        given:
            def excessMoneyCheckCommand = new ExcessMoneyCheckCommand(10L, SiteCurrency.SGD, Instant.now())
            doReturn(TestFixtures.aPersonalProfile()).when(profileClient).getProfileById(eq(excessMoneyCheckCommand.profileId()))
        expect:
            webTestClient.post()
                .uri("/excess-money/manual/check/excessmoney").body(excessMoneyCheckCommand)
                .headers(getBackofficeHeaders(Roles.ROLE_TRANSFER_EXCESS_MONEY_VIEW))
                .exchange()
                .expectStatus().isOk()
            verify(excessMoneyCheckPipeline, times(1)).process(eq(excessMoneyCheckCommand.profileId()), eq(SiteCurrency.SGD), any(), any(), any())
    }

    // Removed engineer access to this endpoint, we should not be withdrawing excess money from profiles manually on behalf of customers
    def "excess money transfer endpoint schedules transfer task for actors with correct roles"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").body(new ExcessMoneyAccountModel(
                userProfileId: 200L,
                recipientId: 22L))
                .headers(getBackofficeHeaders(Roles.ROLE_SOUTHEAST_ASIA_DEV))
                .exchange()
                .expectStatus().isForbidden()
            verify(excessMoneyTransferService, times(0)).scheduleExcessMoneyTransferTask(any(), any())
    }

    def "excess money transfer endpoint schedules transfer task for incoming request from authorised service"() {
        expect:
            webTestClient.post()
                .uri("/excess-money/transfer").body(new ExcessMoneyAccountModel(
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
                .uri("/excess-money/transfer").body(new ExcessMoneyAccountModel(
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
            GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
                .currency(SiteCurrency.SGD)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .ownerships(List.of(OwnershipValue.OWNER))
                .build()
            MoneyValue amount = new MoneyValue(BigDecimal.valueOf(21000), SiteCurrency.SGD)
            doReturn(profile).when(profileClient).getProfileById(profileId)
            AvailableFundsResponse availableFunds = getAvailableFundsResponse(amount)
            doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
            mockSingaporeLimitProviderResponse()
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
        doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            // assumes rate is 1:1
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeldInCash=true")
                .headers(spiffeAuthMocking.headersFor(Services.NOTIFICATION_SERVICE).rest())
                .exchange()
                .expectStatus().isNoContent()
    }

    def "excess money money-held endpoint returns limit correctly for #service"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("SG")
            .withCountryIso3Code("SGP")
            .build()
        doReturn(profile).when(profileClient).getProfileById(profileId)
        mockSingaporeLimitProviderResponse()
        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeldInCash=false")
                .headers(spiffeAuthMocking.headersFor(service).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("{\"moneyHeldInCash\":null,\"limitAmount\":{\"value\":20000,\"currency\":\"SGD\"}}")
        where:
            service << [Services.NOTIFICATION_SERVICE, Services.CRITICAL_COMMS, Services.ASIA_GATEWAY, Services.MM_RULE_EXECUTOR]
    }

    def "excess money money-held endpoint rejects incoming request from un-authorised service"() {
        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeldInCash=false")
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
    }

    def "excess money money-held endpoint returns no content when no limit is applicable"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("US")
            .withCountryIso3Code("USA")
            .build()
        doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/money-held?includeMoneyHeld=true")
                .headers(spiffeAuthMocking.headersFor(Services.NOTIFICATION_SERVICE).rest())
                .exchange()
                .expectStatus().isNoContent()
    }

    def "excess money deposit-limit endpoint returns deposit limit correctly"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("SG")
            .withCountryIso3Code("sgp")
            .build()

        SiteCurrency sgd = SiteCurrency.SGD
        GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
            .currency(sgd)
            .allowOtherCurrencies(true)
            .ignoreConversionFees(true)
            .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
            .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .ownerships(List.of(OwnershipValue.OWNER))
            .build()

        MoneyValue sgdAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD)
        BalanceValue sgdBalance = new BalanceValue()
        sgdBalance.setCurrency(SiteCurrency.SGD)
        sgdBalance.setAmount(sgdAmount)
        sgdBalance.setInvestmentState("NOT_INVESTED")
        AvailableFundsResponse availableFunds = getAvailableFundsResponse(sgdAmount)

        doReturn(profile).when(profileClient).getProfileById(profileId)
        doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
        mockSingaporeLimitProviderResponse()

        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/deposit-limit")
                .headers(spiffeAuthMocking.headersFor(Services.API_PARTNER_ORCHESTRATOR).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("{\"remainingContributionAmount\":{\"value\":19000,\"currency\":\"SGD\"},\"limitAmount\":{\"value\":20000,\"currency\":\"SGD\"}}")
    }

    def "excess money deposit-limit endpoint returns deposit limit in correct currency"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("SG")
            .withCountryIso3Code("sgp")
            .build()

        SiteCurrency usd = SiteCurrency.USD
        GetAvailableFundsQuery availableFundsQuery = GetAvailableFundsQuery.builder()
            .currency(usd)
            .allowOtherCurrencies(true)
            .ignoreConversionFees(true)
            .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
            .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .ownerships(List.of(OwnershipValue.OWNER))
            .build()

        MoneyValue sgdAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD)
        AvailableFundsResponse availableFunds = getAvailableFundsResponse(sgdAmount)

        rateClient.addRate(SiteCurrency.USD, SiteCurrency.SGD, 10)
        rateClient.addRate(SiteCurrency.SGD, SiteCurrency.USD, 0.1)

        doReturn(profile).when(profileClient).getProfileById(profileId)
        doReturn(availableFunds).when(balanceClient).getAvailableFunds(profileId, availableFundsQuery)
        mockSingaporeLimitProviderResponse()

        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/deposit-limit?currency=USD")
                .headers(spiffeAuthMocking.headersFor(Services.API_PARTNER_ORCHESTRATOR).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json("{\"remainingContributionAmount\":{\"value\":1000,\"currency\":\"USD\"},\"limitAmount\":{\"value\":20000,\"currency\":\"SGD\"}}")
    }

    def "excess money deposit-limit endpoint returns empty response when limit is not applicable"() {
        def profileId = 200L
        Profile profile = PersonalProfileTestBuilder
            .aPersonalProfile(profileId)
            .withCountryIso2Code("US")
            .withCountryIso3Code("USA")
            .build()
        doReturn(profile).when(profileClient).getProfileById(profileId)
        expect:
            // assumes rate is 1:1
            webTestClient.get()
                .uri("/excess-money/profiles/200/deposit-limit")
                .headers(spiffeAuthMocking.headersFor(Services.API_PARTNER_ORCHESTRATOR).rest())
                .exchange()
                .expectStatus().isNoContent()
    }

    def "excess money deposit limit endpoint rejects incoming request from un-authorised service"() {
        expect:
            webTestClient.get()
                .uri("/excess-money/profiles/200/deposit-limit")
                .headers(spiffeAuthMocking.headersFor(Services.SELF_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
    }

    private static AvailableFundsResponse getAvailableFundsResponse(MoneyValue amount) {
        return new AvailableFundsResponse(amount, new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD), amount, List.of())
    }

    private mockSingaporeLimitProviderResponse() {
        doReturn(BigDecimal.valueOf(20000L)).when(singaporeLimitProvider).getLimitAmount(any(Profile))
        doReturn(BigDecimal.valueOf(20000L)).when(singaporeLimitProvider).getTargetBalanceAmountAfterExcessRefund(any(Profile))
        doReturn(SiteCurrency.SGD).when(singaporeLimitProvider).getLimitCurrency()
    }
}
