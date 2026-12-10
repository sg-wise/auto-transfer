package com.transferwise.autotransfer.client.quote

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.client.ClientException
import com.transferwise.autotransfer.factory.QuoteResponseFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.wise.balance.interfaces.vo.MoneyValue
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.reactive.function.client.WebClientResponseException

import static com.github.tomakehurst.wiremock.client.WireMock.created
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson
import static com.github.tomakehurst.wiremock.client.WireMock.post
import static com.github.tomakehurst.wiremock.client.WireMock.serverError
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo
import static com.google.common.net.HttpHeaders.CONTENT_TYPE
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestQuoteClientIntSpec extends BaseIntegrationSpec {
    @Autowired
    private RestQuoteClient client

    @Autowired
    private WireMockServer wireMockServer

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/quote-service'

    def cleanup() {
        wireMockServer.resetAll()
    }

    def "newQuoteWithRecipient calls correct endpoint and returns correct response when payInMethod=#payInMethod"() {
        given:
            def profile = new PersonalProfile(userId: 123L, id: 999L)
            def recipientId = 420L
            def quoteType = QuoteClient.QuoteType.REGULAR
            def configOverrides = QuoteClient.ConfigurationOverrides.builder().hasAmountLimits(true).payInMethod(payInMethod).build()
            def source = new MoneyValue(BigDecimal.valueOf(100.12), SiteCurrency.USD)
            def target = new MoneyValue(BigDecimal.valueOf(7000.34), SiteCurrency.INR)
        and:
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/internal/v2/quotes/"))
                            .withRequestBody(equalToJson("""
                                {
                                    "user": ${profile.userId},
                                    "profile": ${profile.id},
                                    "sourceCurrency": "${source.currency.name()}",
                                    "targetCurrency": "${target.currency.name()}",
                                    "sourceAmount": ${source.value.toPlainString()},
                                    "targetAccount": ${recipientId},
                                    "type": "${quoteType.name()}",
                                    "amountLimits": ${configOverrides.hasAmountLimits}${payInJson}
                                }
                            """.toString().trim()))
                            .willReturn(created().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE)
                                    .withBody(jsonConverter.fromObject(
                                            QuoteResponseFactory.aQuoteResponse(
                                                    "quote-uuid",
                                                    profile.id,
                                                    source,
                                                    target,
                                                    BigDecimal.valueOf(123)
                                            )

                                    ))))
        when:
            def response = client.newQuoteWithRecipient(source.getCurrency(), target.getCurrency(), source.getValue(), profile, recipientId, quoteType, configOverrides)
        then:
            response.getId() == "quote-uuid"
            noExceptionThrown()
        where:
            payInMethod | payInJson
            null        | ''
            "BALANCE"   | ',\n"payInMethod": "BALANCE",\n"preferredPayIn": "BALANCE"'
    }

    def "newQuoteWithTargetAmount sends target amount and payInMethod=#payInMethod"() {
        given:
            def profile = new PersonalProfile(userId: 321L, id: 888L)
            def recipientId = 640L
            def quoteType = QuoteClient.QuoteType.REGULAR
            def configOverrides = QuoteClient.ConfigurationOverrides.builder().hasAmountLimits(false).payInMethod(payInMethod).build()
            def source = new MoneyValue(BigDecimal.valueOf(308.64), SiteCurrency.USD)
            def target = new MoneyValue(BigDecimal.valueOf(278.43), SiteCurrency.EUR)
        and:
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/internal/v2/quotes/"))
                            .withRequestBody(equalToJson("""
                                {
                                    "user": ${profile.userId},
                                    "profile": ${profile.id},
                                    "sourceCurrency": "${source.currency.name()}",
                                    "targetCurrency": "${target.currency.name()}",
                                    "targetAmount": ${target.value.toPlainString()},
                                    "targetAccount": ${recipientId},
                                    "type": "${quoteType.name()}",
                                    "amountLimits": ${configOverrides.hasAmountLimits}${payInJson}
                                }
                            """.toString().trim()))
                            .willReturn(created().withHeader(CONTENT_TYPE, APPLICATION_JSON_VALUE)
                                    .withBody(jsonConverter.fromObject(
                                            QuoteResponseFactory.aQuoteResponse(
                                                    "target-quote-uuid",
                                                    profile.id,
                                                    source,
                                                    target,
                                                    BigDecimal.valueOf(456)
                                            )
                                    ))))
        when:
            def response = client.newQuoteWithTargetAmount(source.getCurrency(), target.getCurrency(), target.getValue(), profile, recipientId, quoteType, configOverrides)
        then:
            response.getId() == "target-quote-uuid"
        where:
            payInMethod | payInJson
            null        | ''
            "BALANCE"   | ',\n"payInMethod": "BALANCE",\n"preferredPayIn": "BALANCE"'
    }

    def "newQuoteWithRecipient throws wrapped exception upon error"() {
        given:
            def profile = new PersonalProfile(userId: 123L, id: 999L)
            def recipientId = 420L
            def quoteType = QuoteClient.QuoteType.REGULAR
            def configOverrides = QuoteClient.ConfigurationOverrides.noOverrides()
            def source = new MoneyValue(BigDecimal.valueOf(100.12), SiteCurrency.USD)
            def target = new MoneyValue(BigDecimal.valueOf(7000.34), SiteCurrency.INR)
        and:
            wireMockServer
                .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/internal/v2/quotes/"))
                    .withRequestBody(equalToJson("""
                                {
                                    "user": ${profile.userId},
                                    "profile": ${profile.id},
                                    "sourceCurrency": "${source.currency.name()}",
                                    "targetCurrency": "${target.currency.name()}",
                                    "sourceAmount": ${source.value.toPlainString()},
                                    "targetAccount": ${recipientId},
                                    "type": "${quoteType.name()}",
                                    "amountLimits": ${configOverrides.hasAmountLimits}
                                }
                            """.toString().trim()))
                    .willReturn(serverError()))
        when:
            client.newQuoteWithRecipient(source.getCurrency(), target.getCurrency(), source.getValue(), profile, recipientId, quoteType, configOverrides)
        then:
            def ex = thrown(ClientException)
            ex.getCause() instanceof WebClientResponseException.InternalServerError
            ex.isTransient()
    }
}
