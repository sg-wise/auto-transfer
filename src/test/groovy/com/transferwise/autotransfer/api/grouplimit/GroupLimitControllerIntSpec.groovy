package com.transferwise.autotransfer.api.grouplimit

import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Unroll

import static org.mockito.Mockito.doReturn

class GroupLimitControllerIntSpec extends BaseControllerSpec {

    @Unroll
    def "getGroupLimit endpoint returns group limit data for #country.name()"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), currency, balanceId)

            def mca = BalanceHelper.makeMultiCurrencyAccount(
                balanceValue.getGroupId(),
                "KID",
                BigDecimal.valueOf(500),
                currency
            )

            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(Optional.of(balanceValue)).when(balanceClient).getBalance(profileId, balanceId)
            doReturn(Optional.of(mca)).when(balanceClient).getMultiCurrencyAccountById(profileId, balanceValue.getGroupId())
            rateClient.addRate(currency, currency, 1.0)

        expect:
            webTestClient.get()
                .uri("/v1/profiles/${profileId}/group-limit/${balanceId}")
                .headers(spiffeAuthMocking.headersFor(Services.MM_RULE_EXECUTOR).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .json('{"groupType":"KID","currencyIso3":"' + currencyCode + '","limitAmount":' + expectedLimit + ',"moneyHeldInLimitCurrency":500}')

        where:
            country    | currency         | currencyCode | expectedLimit
            Country.AU | SiteCurrency.AUD | "AUD"        | 999
            Country.NZ | SiteCurrency.NZD | "NZD"        | 999
            Country.SG | SiteCurrency.SGD | "SGD"        | 1000
    }

    @Unroll
    def "getGroupLimit endpoint returns 204 No Content when there is no limit"() {
        given:
            def profileId = 123L
            def balanceId = 456L

            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            doReturn(profile).when(profileClient).getProfileById(profileId)

        expect:
            webTestClient.get()
                .uri("/v1/profiles/${profileId}/group-limit/${balanceId}")
                .headers(spiffeAuthMocking.headersFor(Services.MM_RULE_EXECUTOR).rest())
                .exchange()
                .expectStatus().isNoContent()
        where:
            country << [Country.US, Country.GB, Country.DE, Country.FR, Country.CA, Country.JP]
    }

    def "getGroupLimit endpoint returns 403 when called from unauthorized service"() {
        given:
            def profileId = 123L
            def balanceId = 456L

        expect:
            webTestClient.get()
                .uri("/v1/profiles/${profileId}/group-limit/${balanceId}")
                .headers(spiffeAuthMocking.headersFor(Services.FORBIDDEN_SERVICE).rest())
                .exchange()
                .expectStatus().isForbidden()
    }

    def "getGroupLimit endpoint returns 400 when path variables are non numeric"() {
        expect:
            webTestClient.get()
                .uri("/v1/profiles/invalid/group-limit/invalid")
                .headers(spiffeAuthMocking.headersFor(Services.MM_RULE_EXECUTOR).rest())
                .exchange()
                .expectStatus().isBadRequest()
    }

    @Unroll
    def "scheduleMoveGroupExcessFunds endpoint returns 200 and schedules task for #scenario"() {
        given:
            def profileId = 123L
        expect:
            def response = webTestClient.post()
                .uri { uriBuilder ->
                    uriBuilder.path("/v1/profiles/${profileId}/group-limit/move-excess-funds")
                        .queryParam("balanceId", balanceId)
                    if (groupId != null) {
                        uriBuilder.queryParam("groupId", groupId)
                    }
                    uriBuilder.build()
                }
                .headers(spiffeAuthMocking.headersFor(Services.MM_RULE_EXECUTOR).rest())
                .exchange()
                .expectStatus().isOk()
                .expectBody(UUID.class)
                .returnResult()
                .getResponseBody()

            response != null
            testTaskHelper.getTasks("MOVE_GROUP_EXCESS_FUND", null).size() == 1

        where:
            scenario                          | balanceId | groupId
            "balanceId only"                  | 456L      | null
            "balanceId and groupId"           | 456L      | 789L
    }

    @Unroll
    def "scheduleMoveGroupExcessFunds endpoint returns 400 when #scenario"() {
        given:
            def profileId = 123L
        expect:
            webTestClient.post()
                .uri { uriBuilder ->
                    def builder = uriBuilder.path("/v1/profiles/${profileId}/group-limit/move-excess-funds")
                    if (balanceIdParam != null) {
                        builder.queryParam("balanceId", balanceIdParam)
                    }
                    if (groupIdParam != null) {
                        builder.queryParam("groupId", groupIdParam)
                    }
                    builder.build()
                }
                .headers(spiffeAuthMocking.headersFor(Services.MM_RULE_EXECUTOR).rest())
                .exchange()
                .expectStatus().isBadRequest()

        where:
            scenario                    | balanceIdParam | groupIdParam
            "balanceId is missing"      | null           | null
            "balanceId is invalid"      | "invalid"      | null
            "groupId is invalid"        | "456"          | "invalid"
            "balanceId is not a number" | "abc"          | null
    }

    def cleanup() {
        testTaskHelper.resetTasks()
    }
}
