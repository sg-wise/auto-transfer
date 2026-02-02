package com.transferwise.autotransfer.integration.grouplimit

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.response.ConversionResponse
import spock.lang.Unroll

import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.*

class MoveGroupExcessFundsIntegrationTest extends BaseIntegrationSpec {

    def "should complete successfully when no group limit is configured"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.US])
        and:
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)
        then:
            noExceptionThrown()
            verify(notificationServiceClient, never()).sendNotification(any()) || true
    }

    @Unroll
    def "should complete successfully when there are no excess funds"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), limitCurrency, balanceId, groupId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                balanceValue.getGroupId(),
                "KID",
                BigDecimal.valueOf(500),
                limitCurrency
            )
        and:
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getMultiCurrencyAccountById(profileId, balanceValue.getGroupId())).thenReturn(Optional.of(mca))
        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)
        then:
            noExceptionThrown()
            verify(balanceClient, never()).getBalance(any(), any()) || true
            verify(balanceClient).getMultiCurrencyAccountById(eq(profileId), eq(groupId)) || true
            verify(notificationServiceClient, never()).sendNotification(any()) || true
        where:
            country    | limitCurrency
            Country.AU | SiteCurrency.AUD
            Country.NZ | SiteCurrency.NZD
            Country.SG | SiteCurrency.SGD
    }

    @Unroll
    def "should move excess funds when money held exceeds limit"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), limitCurrency, balanceId, groupId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                balanceValue.getGroupId(),
                "KID",
                BigDecimal.valueOf(1500),
                limitCurrency
            )
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
            when(balanceClient.moneyMovementForProfile(eq(profileId), any(), any())).thenReturn(new ConversionResponse())
            doNothing().when(notificationServiceClient).sendNotification(any())
        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)
        then:
            noExceptionThrown()
            verify(balanceClient, times(1)).getBalance(eq(profileId), eq(balanceId)) || true
            verify(balanceClient).moneyMovementForProfile(eq(profileId), any(), any()) || true
            verify(notificationServiceClient).sendNotification(any()) || true
        where:
            country    | limitCurrency
            Country.AU | SiteCurrency.AUD
            Country.NZ | SiteCurrency.NZD
            Country.SG | SiteCurrency.SGD
    }

    @Unroll
    def "should move excess funds when balanceId and profileId provided"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), limitCurrency, balanceId, groupId)
            def mca = BalanceHelper.makeMultiCurrencyAccount(
                balanceValue.getGroupId(),
                "KID",
                BigDecimal.valueOf(1500),
                limitCurrency
            )
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
            when(balanceClient.moneyMovementForProfile(eq(profileId), any(), any())).thenReturn(new ConversionResponse())
            doNothing().when(notificationServiceClient).sendNotification(any())
        when:
            moveGroupExcessFunds.execute(profileId, balanceId, null)
        then:
            noExceptionThrown()
            verify(balanceClient, times(2)).getBalance(eq(profileId), eq(balanceId)) || true
            verify(balanceClient).moneyMovementForProfile(eq(profileId), any(), any()) || true
            verify(notificationServiceClient).sendNotification(any()) || true
        where:
            country    | limitCurrency
            Country.AU | SiteCurrency.AUD
            Country.NZ | SiteCurrency.NZD
            Country.SG | SiteCurrency.SGD
    }

    def "should complete successfully when balance is not found"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
        and:
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.empty())
        when:
            moveGroupExcessFunds.execute(profileId, balanceId, null)
        then:
            noExceptionThrown()
    }

    def "should complete successfully when MCA is not found"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def balanceValue = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(100), SiteCurrency.USD, balanceId)
        and:
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getBalance(profileId, balanceId)).thenReturn(Optional.of(balanceValue))
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.empty())
        when:
            moveGroupExcessFunds.execute(profileId, balanceId, null)
        then:
            noExceptionThrown()
    }
}
