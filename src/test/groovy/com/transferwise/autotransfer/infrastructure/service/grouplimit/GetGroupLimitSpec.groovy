package com.transferwise.autotransfer.infrastructure.service.grouplimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.infrastructure.service.common.RateService
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccountsResponse
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import spock.lang.Specification
import spock.lang.Unroll

class GetGroupLimitSpec extends Specification {

    GetGroupLimit getGroupLimit
    BalanceClient balanceClient
    ProfileService profileService
    RateService rateService

    def setup() {
        balanceClient = Mock(BalanceClient)
        profileService = Mock(ProfileService)
        rateService = Mock(RateService)
        getGroupLimit = new GetGroupLimit(balanceClient, profileService, rateService)
    }

    @Unroll
    def "[execute] Happy case with balanceId - successfully get group limit for #country with #currency currency"() {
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

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balanceValue)
            1 * balanceClient.getMultiCurrencyAccountById(profileId, balanceValue.getGroupId()) >> Optional.of(mca)
            1 * rateService.getRate(currency, limitCurrency) >> BigDecimal.valueOf(exchangeRate)

        and:
            result.isPresent()
            result.get().groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result.get().groupLimit().currency() == limitCurrency
            result.get().groupLimit().groupType() == "KID"
            result.get().moneyHeldInLimitCurrency() == BigDecimal.valueOf(expectedMoneyHeld)

        where:
            country     | currency         | limitCurrency    | exchangeRate | expectedLimitAmount | expectedMoneyHeld
            Country.AU  | SiteCurrency.AUD | SiteCurrency.AUD | 1.0         | 999                 | 500
            Country.NZ  | SiteCurrency.NZD | SiteCurrency.NZD | 1.0         | 999                 | 500
            Country.SG  | SiteCurrency.SGD | SiteCurrency.SGD | 1.0         | 1000                | 500
            Country.SG  | SiteCurrency.USD | SiteCurrency.SGD | 1.4         | 1000                | 700
    }

    @Unroll
    def "[execute] Happy case with groupId - successfully get group limit for #country with #currency currency"() {
        given:
            def profileId = 123L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])

            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                "KID",
                BigDecimal.valueOf(500),
                currency
            )

        when:
            def result = getGroupLimit.execute(profileId, null, groupId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            0 * balanceClient.getBalance(_, _)
            1 * balanceClient.getMultiCurrencyAccountById(profileId, groupId) >> Optional.of(mca)
            1 * rateService.getRate(currency, limitCurrency) >> BigDecimal.valueOf(exchangeRate)

        and:
            result.isPresent()
            result.get().groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result.get().groupLimit().currency() == limitCurrency
            result.get().groupLimit().groupType() == "KID"
            result.get().moneyHeldInLimitCurrency() == BigDecimal.valueOf(expectedMoneyHeld)

        where:
            country     | currency         | limitCurrency    | exchangeRate | expectedLimitAmount | expectedMoneyHeld
            Country.AU  | SiteCurrency.AUD | SiteCurrency.AUD | 1.0         | 999                 | 500
            Country.NZ  | SiteCurrency.NZD | SiteCurrency.NZD | 1.0         | 999                 | 500
            Country.SG  | SiteCurrency.SGD | SiteCurrency.SGD | 1.0         | 1000                | 500
            Country.SG  | SiteCurrency.USD | SiteCurrency.SGD | 1.4         | 1000                | 700
    }

    @Unroll
    def "[execute] Happy case with profileId - successfully get all group limits for #country"() {
        given:
            def profileId = 123L
            def groupId1 = 789L
            def groupId2 = 790L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])

            def mca1 = BalanceHelper.makeMultiCurrencyAccount(
                groupId1,
                "KID",
                BigDecimal.valueOf(500),
                currency
            )
            def mca2 = BalanceHelper.makeMultiCurrencyAccount(
                groupId2,
                "KID",
                BigDecimal.valueOf(1200),
                currency
            )
            def allMca = BalanceHelper.makeMultiCurrencyAccountsResponse([mca1, mca2])

        when:
            def result = getGroupLimit.execute(profileId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceClient.getMultiCurrencyAccounts(profileId) >> allMca
            2 * rateService.getRate(currency, limitCurrency) >> BigDecimal.valueOf(exchangeRate)

        and:
            result.size() == 2
            result[0].groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result[0].groupLimit().currency() == limitCurrency
            result[0].groupLimit().groupType() == "KID"
            result[0].moneyHeldInLimitCurrency() == BigDecimal.valueOf(expectedMoneyHeld1)
            result[1].groupLimit().amount() == BigDecimal.valueOf(expectedLimitAmount)
            result[1].groupLimit().currency() == limitCurrency
            result[1].groupLimit().groupType() == "KID"
            result[1].moneyHeldInLimitCurrency() == BigDecimal.valueOf(expectedMoneyHeld2)

        where:
            country     | currency         | limitCurrency    | exchangeRate | expectedLimitAmount | expectedMoneyHeld1 | expectedMoneyHeld2
            Country.AU  | SiteCurrency.AUD | SiteCurrency.AUD | 1.0         | 999                 | 500                | 1200
            Country.NZ  | SiteCurrency.NZD | SiteCurrency.NZD | 1.0         | 999                 | 500                | 1200
            Country.SG  | SiteCurrency.SGD | SiteCurrency.SGD | 1.0         | 1000                | 500                | 1200
            Country.SG  | SiteCurrency.USD | SiteCurrency.SGD | 1.4         | 1000                | 700                | 1680
    }

    @Unroll
    def "[execute] Returns empty when profile country #country doesn't have a group limit configuration"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            0 * balanceClient.getBalance(_, _)

        and:
            result.isEmpty()

        where:
            country << [Country.US, Country.GB, Country.DE, Country.FR, Country.CA]
    }

    @Unroll
    def "[execute] Returns empty when balance client returns #scenario"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceClient.getBalance(profileId, balanceId) >> balanceResponse
            0 * balanceClient.getMultiCurrencyAccountById(_, _)

        and:
            result.isEmpty()

        where:
            scenario                        | balanceResponse
            "Optional.empty()"              | Optional.empty()
            "balance with null groupId"     | Optional.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.SGD, 456L, null))
    }

    def "[execute] Returns empty when getMCAbyId returns empty"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.SGD, balanceId)

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balanceValue)
            1 * balanceClient.getMultiCurrencyAccountById(profileId, balanceValue.getGroupId()) >> Optional.empty()

        and:
            result.isEmpty()
    }

    @Unroll
    def "[execute] Returns empty when MCA has wrong account type #accountType for #country"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.SGD, balanceId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                balanceValue.getGroupId(),
                accountType,
                BigDecimal.valueOf(500),
                SiteCurrency.SGD
            )

        when:
            def result = getGroupLimit.execute(profileId, balanceId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balanceValue)
            1 * balanceClient.getMultiCurrencyAccountById(profileId, balanceValue.getGroupId()) >> Optional.of(mca)
            0 * rateService.getRate(_, _)

        and:
            result.isEmpty()

        where:
            country     | accountType
            Country.AU  | "TEAM"
            Country.NZ  | "SHARED"
            Country.SG  | "MAIN"
    }

    @Unroll
    def "[execute] Returns empty list for profileId when #scenario"() {
        given:
            def profileId = 123L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def allMca = BalanceHelper.makeMultiCurrencyAccountsResponse(mcaList)

        when:
            def result = getGroupLimit.execute(profileId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            balanceClientCallCount * balanceClient.getMultiCurrencyAccounts(profileId) >> allMca
            0 * rateService.getRate(_, _)

        and:
            result.isEmpty()

        where:
            scenario                            | country    | mcaList                                                                                      | balanceClientCallCount
            "profile country has no limit"      | Country.US | [BalanceHelper.makeMultiCurrencyAccount(1L, "KID", BigDecimal.valueOf(1000), SiteCurrency.USD)] | 0
            "profile has no MCA"                | Country.AU | []                                                                                           | 1
            "profile has no MCA of correct type"| Country.SG | [BalanceHelper.makeMultiCurrencyAccount(1L, "TEAM", BigDecimal.valueOf(1000), SiteCurrency.SGD)] | 1
    }

    @Unroll
    def "hasGroupExcessFunds with balanceId and groupId returns #expected when money held is #moneyHeld and limit is #limitAmount"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.AUD, balanceId, groupId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                "KID",
                moneyHeld,
                SiteCurrency.AUD
            )

        when:
            def result = getGroupLimit.hasGroupExcessFunds(profileId, balanceId, groupId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            0 * balanceClient.getBalance(_, _)
            1 * balanceClient.getMultiCurrencyAccountById(profileId, groupId) >> Optional.of(mca)
            1 * rateService.getRate(SiteCurrency.AUD, SiteCurrency.AUD) >> BigDecimal.ONE

        and:
            result == expected

        where:
            moneyHeld                | limitAmount | expected
            BigDecimal.valueOf(1000) | 999         | true
            BigDecimal.valueOf(999)  | 999         | false
            BigDecimal.valueOf(500)  | 999         | false
    }

    @Unroll
    def "hasGroupExcessFunds with balanceId returns #expected when money held is #moneyHeld and limit is #limitAmount"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.AUD, balanceId, groupId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                groupId,
                "KID",
                moneyHeld,
                SiteCurrency.AUD
            )

        when:
            def result = getGroupLimit.hasGroupExcessFunds(profileId, balanceId, null)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balanceValue)
            1 * balanceClient.getMultiCurrencyAccountById(profileId, groupId) >> Optional.of(mca)
            1 * rateService.getRate(SiteCurrency.AUD, SiteCurrency.AUD) >> BigDecimal.ONE

        and:
            result == expected

        where:
            moneyHeld                | limitAmount | expected
            BigDecimal.valueOf(1000) | 999         | true
            BigDecimal.valueOf(999)  | 999         | false
            BigDecimal.valueOf(500)  | 999         | false
    }

    @Unroll
    def "hasGroupExcessFunds with profileId returns false when #scenario"() {
        given:
            def profileId = 123L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def allMca = BalanceHelper.makeMultiCurrencyAccountsResponse(mcaList)

        when:
            def result = getGroupLimit.hasGroupExcessFunds(profileId)

        then:
            1 * profileService.getProfileById(profileId) >> profile
            balanceClientCallCount * balanceClient.getMultiCurrencyAccounts(profileId) >> allMca
            rateCallCount * rateService.getRate(_, _) >> BigDecimal.ONE

        and:
            !result

        where:
            scenario                                                  | country    | mcaList                                                                                        | balanceClientCallCount | rateCallCount
            "profile country has no limit"                            | Country.US | [BalanceHelper.makeMultiCurrencyAccount(1L, "KID", BigDecimal.valueOf(1000), SiteCurrency.USD)] | 0                      | 0
            "profile has no MCA"                                      | Country.AU | []                                                                                             | 1                      | 0
            "profile has no MCA of correct type"                      | Country.SG | [BalanceHelper.makeMultiCurrencyAccount(1L, "TEAM", BigDecimal.valueOf(1000), SiteCurrency.SGD)] | 1                      | 0
            "profile has no MCA with correct type that breaches limit"| Country.AU | [BalanceHelper.makeMultiCurrencyAccount(1L, "KID", BigDecimal.valueOf(500), SiteCurrency.AUD)]  | 1                      | 1
    }

}
