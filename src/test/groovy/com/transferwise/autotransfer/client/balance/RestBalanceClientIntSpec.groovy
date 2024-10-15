package com.transferwise.autotransfer.client.balance

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.command.CreateWithdrawalCommand
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.query.GetAvailableFundsQuery
import com.wise.balance.interfaces.response.AccountResponse
import com.wise.balance.interfaces.response.AvailableFundsResponse
import com.wise.balance.interfaces.response.EligibilityResponse
import com.wise.balance.interfaces.response.WithdrawalResponse
import com.wise.balance.interfaces.vo.*
import com.wise.balance.interfaces.vo.v2.BalanceWithBankDetailsValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import org.springframework.beans.factory.annotation.Autowired

import java.time.ZonedDateTime

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_CHANNEL_TRANSFER
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestBalanceClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private RestBalanceClient balanceClient

    private static final String WIREMOCK_ENDPOINT_TEST_PREFIX = "/balance-service"

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "isProfileReceiveOnlyEligible works"() {
        given:
            def profileId = 123L
            def expectedResponse = EligibilityResponse.builder()
                    .eligible(true)
                    .eligibilityCode("eligible")
                    .accountType(AccountTypeValue.RECEIVE_ONLY.name())
                    .build()
        and:
            wireMockServer.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/borderless-accounts/eligibility?profileId=${profileId}"))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
        when:
            def response = balanceClient.isProfileReceiveOnlyEligible(profileId)
        then:
            noExceptionThrown()
            response
    }

    def "getBorderlessEligibility works"() {
        given:
            def profileId = 123L
            def expectedResponse = EligibilityResponse.builder()
                    .eligible(true)
                    .eligibilityCode("eligible")
                    .accountType(AccountTypeValue.RECEIVE_ONLY.name())
                    .build()
        and:
            wireMockServer.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/borderless-accounts/eligibility?profileId=${profileId}"))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
        when:
            def response = balanceClient.getBorderlessEligibility(profileId).blockOptional()
        then:
            noExceptionThrown()
            response.get().eligible
            response.get().eligibilityCode == "eligible"
            response.get().accountType == "RECEIVE_ONLY"
    }

    def "getActiveAccount works"() {
        given:
            def profileId = 123L
            def expectedResponse = AccountResponse.builder()
                    .id(111L)
                    .profileId(profileId)
                    .recipientId(222L)
                    .creationTime(ZonedDateTime.now())
                    .modificationTime(ZonedDateTime.now())
                    .active(true)
                    .eligible(true)
                    .balances(List.of(BalanceWithBankDetailsValue.builder()
                            .id(333L)
                            .currency(SiteCurrency.USD)
                            .amount(new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD))
                            .reservedAmount(new MoneyValue(BigDecimal.valueOf(0), SiteCurrency.USD))
                            .visible(true)
                            .creationTime(ZonedDateTime.now())
                            .modificationTime(ZonedDateTime.now())
                            .bankDetails(Collections.emptyList())
                            .build()))
                    .build()
        and:
            wireMockServer.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/profiles/${profileId}/account"))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
        when:
            def response = balanceClient.getActiveAccount(profileId).get()
        then:
            noExceptionThrown()
            response
    }

    def "createWithdrawal works"() {
        given:
            def profileId = 123L
            def uuid = UUID.randomUUID()
            def createWithdrawalCommand = CreateWithdrawalCommand.builder()
                    .allowedSources(List.of(SiteCurrency.USD))
                    .amount(new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD))
                    .channelName(DEPOSIT_CHANNEL_TRANSFER)
                    .channelReferenceId("222")
                    .state(TransactionStateValue.COMPLETED)
                    .build()
            def expectedResponse = WithdrawalResponse.builder()
                    .type(TransactionTypeValue.WITHDRAWAL)
                    .state(TransactionStateValue.COMPLETED)
                    .transactionId(111L)
                    .amount(new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.USD))
                    .debits(Collections.emptyList())
                    .build()
        and:
            wireMockServer.stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/profiles/${profileId}/account/withdrawals"))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
        when:
            def response = balanceClient.createWithdrawal(profileId, uuid, createWithdrawalCommand)
        then:
            noExceptionThrown()
            expectedResponse == response
    }

    def "restBalanceClient calls the correct balance service endpoint with the correct format"() {
        given:
            def profileId = 1L
            def types = List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)
            def includeHidden = false
            def query = BalancesQuery.builder()
                    .types(types)
                    .build()

            List<BalanceValue> expectedResponse = [
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1000), SiteCurrency.EUR),
                    BalanceHelper.makeBalanceValue(BigDecimal.valueOf(2500), SiteCurrency.USD)
            ]
        and:
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v4/internal/profiles/${profileId}/balances?types=${types[0]},${types[1]}&includeHidden=${includeHidden}"))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
        when:
            def result = balanceClient.getProfileBalances(profileId, query)
        then:
            noExceptionThrown()
            result == expectedResponse
    }

    def "restBalanceClient calls getAvailableFunds correctly"() {
        given:
            def profileId = 1L
            GetAvailableFundsQuery query = GetAvailableFundsQuery.builder()
                .currency(SiteCurrency.SGD)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()

            AvailableFundsResponse availableFundsResponse = new AvailableFundsResponse(
                new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD),
                new MoneyValue(BigDecimal.ZERO, SiteCurrency.SGD),
                new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD),
                List.of())
        and:
            wireMockServer
                .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/profiles/${profileId}/account/available-funds?currency=${query.getCurrency()}&investmentStates=${query.getInvestmentStates().get(0)}&allowOtherCurrencies=${query.getAllowOtherCurrencies()}&ignoreConversionFees=${query.getIgnoreConversionFees()}&balanceTypes=${query.getBalanceTypes().get(0)},${query.getBalanceTypes().get(1)}"))
                    .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(availableFundsResponse))))
        when:
            def result = balanceClient.getAvailableFunds(profileId, query)
        then:
            noExceptionThrown()
            result == availableFundsResponse
    }

    def "restBalanceClient calls getAvailableFunds when error faced"() {
        given:
            def profileId = 1L
            GetAvailableFundsQuery query = GetAvailableFundsQuery.builder()
                .currency(SiteCurrency.SGD)
                .allowOtherCurrencies(true)
                .ignoreConversionFees(true)
                .investmentStates(List.of(InvestmentStateValue.NOT_INVESTED))
                .balanceTypes(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()

        and:
            wireMockServer
                .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v2/profiles/${profileId}/account/available-funds?currency=${query.getCurrency()}&investmentStates=${query.getInvestmentStates().get(0)}&allowOtherCurrencies=${query.getAllowOtherCurrencies()}&ignoreConversionFees=${query.getIgnoreConversionFees()}&balanceTypes=${query.getBalanceTypes().get(0)},${query.getBalanceTypes().get(1)}"))
                    .willReturn(serverError()))
        when:
            def result = balanceClient.getAvailableFunds(profileId, query)
        then:
            thrown(BalanceClientException)
            result == null
    }
}
