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
import java.time.Duration;
import java.time.Period;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Optional;
import java.util.stream.Collectors;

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
                .missingExcessRecipientNotificationId("myr-balance-limit-exceed-add-recipient")
                .build(),

            // For Japan, CST cannot hold more than 1M¥ for more than 30 days
            // owner: #east-asia-currencies
            ExcessMoneyRefundRule.builder()
                    .profileCountry(Country.JP)
                    .profileTypes(ImmutableSet.of(ProfileType.PERSONAL, ProfileType.BUSINESS))
                    .limitCurrency(SiteCurrency.JPY)
                    .limitAmount(BigDecimal.valueOf(1_000_000))
                    // TODO - using a 1000JPY buffer, confirm this
                    .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(1_000_000))
                    .refundTime(RefundTime.refundAfterBufferPeriod(Period.ofDays(30), ZoneId.of("Asia/Tokyo")))
                    .includeProfilesWithFeature(Optional.of("jpn_profiles_with_type1_balance_limit")) // for new CSTs & testing
                    .excludeProfilesWithFeature(Optional.of("jpn_profiles_excluded_from_type1_balance_limit"))
                    .missingExcessRecipientNotificationId(null)
                    // TODO - confirm this
                    .excessMoneyNotificationId("jpy_balance_over_threshold")
                    .excessMoneyNotificationIntervals(ImmutableSet.of(1, 7, 14, 21, 28, 29).stream().map(Duration::ofDays).collect(Collectors.toSet()))
                    .build()
        );
    }
}
