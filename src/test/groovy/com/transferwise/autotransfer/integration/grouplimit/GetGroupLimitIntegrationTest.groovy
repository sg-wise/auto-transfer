package com.transferwise.autotransfer.integration.grouplimit

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import spock.lang.Unroll

import static org.mockito.Mockito.*

class GetGroupLimitIntegrationTest extends BaseIntegrationSpec {

    @Unroll
    def "should get group limit for profile in #country with #currency when balanceId given"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def balance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), currency, balanceId, groupId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                balance.getGroupId(),
                "KID",
                BigDecimal.valueOf(500),
                limitCurrency
            )
        and:
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balance))
            when(balanceClient.getMultiCurrencyAccountById(profileId, balance.getGroupId())).thenReturn(Optional.of(mca))

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            result.isPresent()
            result.get().groupLimit().currency() == limitCurrency
            result.get().groupLimit().groupType() == "KID"
            result.get().groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result.get().moneyHeldInLimitCurrency() == BigDecimal.valueOf(500)

        where:
            country    | currency         | limitCurrency    | expectedLimitAmount
            Country.AU | SiteCurrency.AUD | SiteCurrency.AUD | 999
            Country.NZ | SiteCurrency.NZD | SiteCurrency.NZD | 999
            Country.SG | SiteCurrency.SGD | SiteCurrency.SGD | 1000
    }

    @Unroll
    def "should get group limit for profile in #country with #currency when groupId given directly"() {
        given:
            def profileId = 123L
            def groupId = 789L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                "KID",
                BigDecimal.valueOf(500),
                limitCurrency
            )
        and:
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))

        when:
            def result = getGroupLimit.execute(profileId, null, groupId)

        then:
            result.isPresent()
            result.get().groupLimit().currency() == limitCurrency
            result.get().groupLimit().groupType() == "KID"
            result.get().groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result.get().moneyHeldInLimitCurrency() == BigDecimal.valueOf(500)
            verify(balanceClient, never()).getBalance(any(), any()) || true

        where:
            country    | currency         | limitCurrency    | expectedLimitAmount
            Country.AU | SiteCurrency.AUD | SiteCurrency.AUD | 999
            Country.NZ | SiteCurrency.NZD | SiteCurrency.NZD | 999
            Country.SG | SiteCurrency.SGD | SiteCurrency.SGD | 1000
    }

    def "should return empty when profile country has no limits configured"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.US])

            when(profileClient.getProfileById(profileId)).thenReturn(profile)

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            result.isEmpty()
    }

    def "should return empty when balance is not found"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])

            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.empty())

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            result.isEmpty()
    }

    def "should return empty when balance has no groupId"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def balance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.AUD, balanceId, null)



            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balance))

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            result.isEmpty()
    }

    def "should return empty when MCA is not found"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def balance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.AUD, balanceId, 89L)

            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balance))
            when(balanceClient.getMultiCurrencyAccountById(profileId, balance.getGroupId())).thenReturn(Optional.empty())

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            result.isEmpty()
    }

    def "should return empty when MCA has wrong account type"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def balance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.AUD, balanceId, groupId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(profileId, "TEAM")

            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balance))
            when(balanceClient.getMultiCurrencyAccountById(profileId, balance.getGroupId())).thenReturn(Optional.of(mca))

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            result.isEmpty()
    }
}
