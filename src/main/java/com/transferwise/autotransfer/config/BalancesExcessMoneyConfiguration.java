package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountOrUseAssetsToRestoreMca;
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountOrUseAssetsToAvoidMcaRestriction;
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountToAvoidMcaRestriction;
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountToRestoreMca;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.ProfileType;
import ee.tw.rate.core.SimpleRateClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static com.transferwise.autotransfer.config.ExcessMoneyRefundRule.RefundTime;

@Configuration
public class BalancesExcessMoneyConfiguration {

    @Bean
    public ExcessMoneyConditionService excessMoneyConditionService(
        @Qualifier("cached") ProfileClient profileClient,
        @Qualifier("cached") BalanceClient balanceClient,
        SimpleRateClient rateClient,
        FeatureServiceClient featureServiceClient,
        DynamicLimitAmountProvider singaporeDynamicLimitAmountProvider
    ) {
        var excessMoneyLimitRules = Set.of(
            getSingaporeExcessMoneyRefundRule(singaporeDynamicLimitAmountProvider),
            getMalaysiaExcessMoneyRefundRule(),
            getJapanExcessMoneyRefundRule()
        );
        return new ExcessMoneyConditionService(
            profileClient,
            balanceClient,
            rateClient,
            featureServiceClient,
            excessMoneyLimitRules
        );
    }

    @Bean
    public static ExcessMoneyRefundRule getSingaporeExcessMoneyRefundRule(DynamicLimitAmountProvider singaporeDynamicLimitAmountProvider) {

        // For Singapore CST cannot cross 5k SGD at EOD for those without increased limits
        // owner: #apac-mature-markets
        return ExcessMoneyRefundRule.builder()
            .profileCountry(Country.SG)
            .profileTypes(Set.of(ProfileType.PERSONAL))
            .limitCurrency(SiteCurrency.SGD)
            .dynamicLimitAmountProvider(singaporeDynamicLimitAmountProvider)
            .refundTime(RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
            .holdLimitBreachedNotificationTemplate(new SetExternalAccountOrUseAssetsToAvoidMcaRestriction())
            .mcaRestrictedNotificationTemplate(new SetExternalAccountOrUseAssetsToRestoreMca())
            .deactivationConfig(DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION)
            .build();
    }

    @Bean
    public static ExcessMoneyRefundRule getMalaysiaExcessMoneyRefundRule() {
        // For Malaysia CST cannot cross 20k RM at any point
        // owner: #south-east-asia-currencies
        return ExcessMoneyRefundRule.builder()
                .profileCountry(Country.MY)
                .profileTypes(Set.of(ProfileType.PERSONAL))
                .limitCurrency(SiteCurrency.MYR)
                .limitAmount(BigDecimal.valueOf(20_000))
                .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(20_000))
                .refundTime(RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Kuala_Lumpur")))
                .holdLimitBreachedNotificationTemplate(new SetExternalAccountToAvoidMcaRestriction())
                .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
                .deactivationConfig(DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION)
                .build();
    }

    @Bean
    public static ExcessMoneyRefundRule getJapanExcessMoneyRefundRule() {
        // For Japan, CST cannot hold more than 1M¥ for more than 30 days
        // owner: #east-asia-currencies
        return ExcessMoneyRefundRule.builder()
            .profileCountry(Country.JP)
            .profileTypes(Set.of(ProfileType.PERSONAL, ProfileType.BUSINESS))
            .limitCurrency(SiteCurrency.JPY)
            .limitAmount(BigDecimal.valueOf(1_000_000))
            .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(990_000)) // 1% buffer for subsequent market movements
            .refundTime(RefundTime.refundAfterBufferPeriod(Duration.ofDays(30), ZoneId.of("Asia/Tokyo")))
            .includeProfilesWithFeature(Optional.of("jpn_profiles_with_type1_balance_limit")) // for new CSTs & testing
            .excludeProfilesWithFeature(Optional.of("jpn_profiles_excluded_from_type1_balance_limit"))
            .excessMoneyNotificationId("balance-limit-exceed-add-recipient")
            .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
            .excessMoneyNotificationIntervals(Stream.of(1, 14, 28).map(Duration::ofDays).toList())
            .deactivationConfig(DeactivationConfig.END_OF_BUFFER_PERIOD)
            .build();
    }
}
