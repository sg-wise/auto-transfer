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
            Country.AU | SiteCurrency.AUD | SiteCurrency.AUD | 2000
            Country.NZ | SiteCurrency.NZD | SiteCurrency.NZD | 999
            Country.SG | SiteCurrency.SGD | SiteCurrency.SGD | 950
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
            Country.AU | SiteCurrency.AUD | SiteCurrency.AUD | 2000
            Country.NZ | SiteCurrency.NZD | SiteCurrency.NZD | 999
            Country.SG | SiteCurrency.SGD | SiteCurrency.SGD | 950
    }

    @Unroll
    def "should get all group limits for profile in #country when profileId given"() {
        given:
            def profileId = 123L
            def groupId1 = 789L
            def groupId2 = 790L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def mca1 = BalanceHelper.makeMultiCurrencyAccount(
                groupId1,
                "KID",
                BigDecimal.valueOf(500),
                limitCurrency
            )
            def mca2 = BalanceHelper.makeMultiCurrencyAccount(
                groupId2,
                "KID",
                BigDecimal.valueOf(1200),
                limitCurrency
            )
            def mca3 = BalanceHelper.makeMultiCurrencyAccount(
                groupId2,
                "TEAM",
                BigDecimal.valueOf(1200),
                limitCurrency
            )
            def mcaResponse = BalanceHelper.makeMultiCurrencyAccountsResponse([mca1, mca2, mca3])
        and:
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))

        when:
            def result = getGroupLimit.execute(profileId)

        then:
            result.size() == 2
            result[0].groupLimit().currency() == limitCurrency
            result[0].groupLimit().groupType() == "KID"
            result[0].groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result[0].moneyHeldInLimitCurrency() == BigDecimal.valueOf(500)
            result[1].groupLimit().currency() == limitCurrency
            result[1].groupLimit().groupType() == "KID"
            result[1].groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result[1].moneyHeldInLimitCurrency() == BigDecimal.valueOf(1200)

        where:
            country    | limitCurrency    | expectedLimitAmount
            Country.AU | SiteCurrency.AUD | 2000
            Country.NZ | SiteCurrency.NZD | 999
            Country.SG | SiteCurrency.SGD | 950
    }

    @Unroll
    def "should return empty list when profileId given and #scenario"() {
        given:
            def profileId = 123L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def mcaResponse = BalanceHelper.makeMultiCurrencyAccountsResponse(mcaList)
        and:
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))

        when:
            def result = getGroupLimit.execute(profileId)

        then:
            result.isEmpty()

        where:
            scenario                                    | country    | mcaList
            "country has no limit configured"           | Country.US | [BalanceHelper.makeMultiCurrencyAccount(1L, "KID", BigDecimal.valueOf(1000), SiteCurrency.USD)]
            "profile has no MCA"                        | Country.AU | []
            "profile has no MCA type that has a limit"  | Country.AU | [BalanceHelper.makeMultiCurrencyAccount(1L, "TEAM", BigDecimal.valueOf(1000), SiteCurrency.AUD)]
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
