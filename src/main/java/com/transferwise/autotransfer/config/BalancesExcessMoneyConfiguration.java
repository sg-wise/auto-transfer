package com.transferwise.autotransfer.config;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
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

    @Autowired
    private ISystemOptionService systemOptionService;

    @Bean
    public ExcessMoneyConditionService excessMoneyConditionService() {
        return new ExcessMoneyConditionService(
            profileClient,
            balanceClient,
            rateClient,
            featureServiceClient,
            getExcessMoneyLimitRules(systemOptionService)
        );
    }

    public static Collection<ExcessMoneyRefundRule> getExcessMoneyLimitRules(ISystemOptionService systemOptionService) {

        Long sgdExcessMoneyRefundLimitAmount = systemOptionService.getLongValue("SGD_EXCESS_MONEY_REFUND_LIMIT_AMOUNT", 5020);
        Long sgdExcessMoneyRefundTargetBalanceAmount = systemOptionService.getLongValue( "SGD_EXCESS_MONEY_REFUND_TARGET_BALANCE_AMOUNT", 5000);


        Long myrExcessMoneyRefundLimitAmount = systemOptionService.getLongValue("MYR_EXCESS_MONEY_REFUND_LIMIT_AMOUNT", 20_000);
        Long myrExcessMoneyRefundTargetBalanceAmount = systemOptionService.getLongValue( "MYR_EXCESS_MONEY_REFUND_TARGET_BALANCE_AMOUNT", 20_000);

        return ImmutableSet.of(

            // For Singapore CST cannot cross 5k SGD at EOD
            // owner: #sea-currencies
            ExcessMoneyRefundRule.builder()
                .profileCountry(Country.SG)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.SGD)
                .limitAmount(BigDecimal.valueOf(sgdExcessMoneyRefundLimitAmount))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(sgdExcessMoneyRefundTargetBalanceAmount))
                .refundTime(RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
                .missingExcessRecipientNotificationId("sgd-psa-auto-notification")
                .build(),

            // For Malaysia CST cannot cross 20k RM at any point
            // owner: #south-asia-currencies

            ExcessMoneyRefundRule.builder()
                .profileCountry(Country.MY)
                .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.MYR)
                .limitAmount(BigDecimal.valueOf(myrExcessMoneyRefundLimitAmount))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(myrExcessMoneyRefundTargetBalanceAmount))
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
                    .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(990_000)) // 1% buffer for subsequent market movements
                    .refundTime(RefundTime.refundAfterBufferPeriod(Duration.ofDays(30), ZoneId.of("Asia/Tokyo")))
                    .includeProfilesWithFeature(Optional.of("jpn_profiles_with_type1_balance_limit")) // for new CSTs & testing
                    .excludeProfilesWithFeature(Optional.of("jpn_profiles_excluded_from_type1_balance_limit"))
                    .missingExcessRecipientNotificationId(null)
                    .excessMoneyNotificationId("balance-limit-exceed-add-recipient")
                    .excessMoneyNotificationIntervals(ImmutableList.of(1, 28).stream().map(Duration::ofDays).collect(Collectors.toList()))
                    .build()
        );
    }
}
