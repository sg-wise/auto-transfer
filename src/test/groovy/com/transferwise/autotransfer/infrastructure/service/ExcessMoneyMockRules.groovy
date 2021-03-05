package com.transferwise.autotransfer.infrastructure.service

import com.google.common.collect.ImmutableSet
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.utils.SimpleRateImpl
import com.transferwise.balance.api.response.AccountResponse
import com.transferwise.balance.api.vo.MoneyValue
import com.transferwise.balance.api.vo.v2.BalanceWithBankDetailsValue
import com.transferwise.common.domain.Country
import com.transferwise.feature.apiclient.client.FeatureServiceClient
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType
import ee.tw.rate.api.SimpleRateClient
import spock.lang.Specification

import java.time.ZoneId

class ExcessMoneyMockRules {

    def static getDefaultTestRuleForSingapore() {
        ExcessMoneyRefundRule.builder()
                .profileCountry(Country.SG)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.SGD)
                .limitAmount(BigDecimal.valueOf(5020))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .missingExcessRecipientNotificationId("sgd-notification-id")
                .build()
    }

    def static getDefaultTestRuleForMalaysia() {
        ExcessMoneyRefundRule.builder()
                .profileCountry(Country.MY)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.MYR)
                .limitAmount(BigDecimal.valueOf(20_000))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(20_000))
                .refundTime(ExcessMoneyRefundRule.RefundTime.refundImmediately())
                .includeProfilesWithFeature(Optional.of("myr_mys_license_profiles")) // for new CSTs & testing
                .excludeProfilesWithFeature(Optional.of("myr_ltd_license_offboarding_profiles")) // for ~200 CSTs who will be given 2 months to get their account within the limit
                .missingExcessRecipientNotificationId("sgd-notification-id")
                .build()
    }
}
