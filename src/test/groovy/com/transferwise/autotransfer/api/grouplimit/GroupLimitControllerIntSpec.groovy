package com.transferwise.autotransfer.api.grouplimit

import com.transferwise.autotransfer.config.security.Services
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Unroll

import static org.mockito.Mockito.*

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
            country     | currency         | currencyCode | expectedLimit
            Country.AU  | SiteCurrency.AUD | "AUD"        | 999
            Country.NZ  | SiteCurrency.NZD | "NZD"        | 999
            Country.SG  | SiteCurrency.SGD | "SGD"        | 1000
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
}
