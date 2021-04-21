package com.transferwise.autotransfer.config;

import com.google.common.collect.ImmutableSet;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.common.domain.Country;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.ProfileType;
import ee.tw.rate.api.SimpleRateClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Optional;

import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime;

@Configuration
public class BalancesExcessMoneyConfiguration {

    @Autowired
    @Qualifier("cached")
    private ProfileClient profileClient;

    @Autowired
    @Qualifier("cached")
    private BalanceClient balanceClient;

    @Autowired
    private SimpleRateClient rateClient;

    @Autowired
    private FeatureServiceClient featureServiceClient;

    @Bean
    public ExcessMoneyConditionService excessMoneyConditionService() {
        return new ExcessMoneyConditionService(
            profileClient,
            balanceClient,
            rateClient,
            featureServiceClient,
            getExcessMoneyLimitRules()
        );
    }

    public static Collection<ExcessMoneyRefundRule> getExcessMoneyLimitRules() {
        return ImmutableSet.of(

            // For Singapore CST cannot cross 5k SGD at EOD
            // owner: #sea-currencies
            ExcessMoneyRefundRule.builder()
                .profileCountry(Country.SG)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.SGD)
                .limitAmount(BigDecimal.valueOf(5020))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
                .refundTime(RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .missingExcessRecipientNotificationId("sgd-psa-auto-notification")
                .build(),

            // For Malaysia CST cannot cross 20k RM at any point
            // owner: #south-asia-currencies
            ExcessMoneyRefundRule.builder()
                .profileCountry(Country.MY)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.MYR)
                .limitAmount(BigDecimal.valueOf(20_000))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(20_000))
                .refundTime(RefundTime.refundImmediately())
                .includeProfilesWithFeature(Optional.of("myr_mys_license_profiles")) // for new CSTs & testing
                .excludeProfilesWithFeature(Optional.of("myr_ltd_license_offboarding_profiles")) // for ~200 CSTs who will be given 2 months to get their account within the limit & moved to mys license
                .missingExcessRecipientNotificationId("mys-missing-excess-refund-recipient-auto-notification")
                .build()
        );
    }
}
