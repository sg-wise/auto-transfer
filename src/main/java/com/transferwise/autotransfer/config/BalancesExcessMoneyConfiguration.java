package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountOrUseAssetsToRestoreMca;
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountToRestoreMca;
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountOrUseAssetsNearLimitSgpTemplate;
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountOrUseAssetsToAvoidMcaRestriction;
import com.transferwise.autotransfer.config.notification.warning.SetExternalAccountToAvoidMcaRestriction;
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.common.RateService;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.limits.DefaultLimitProvider;
import com.transferwise.autotransfer.infrastructure.service.limits.JapanLimitProvider;
import com.transferwise.autotransfer.infrastructure.service.limits.LimitProvider;
import com.transferwise.autotransfer.infrastructure.service.limits.SingaporeLimitProvider;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.ProfileType;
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
    public GetExcessMoneyRefundRule getExcessMoneyRefundRule(
        Features features,
        SingaporeLimitProvider singaporeLimitProvider,
        JapanLimitProvider japanLimitProvider
    ) {
        var excessMoneyLimitRules = Set.of(
            getSingaporeExcessMoneyRefundRule(singaporeLimitProvider),
            getMalaysiaExcessMoneyRefundRule(),
            getJapanExcessMoneyRefundRule(japanLimitProvider)
        );

        return new GetExcessMoneyRefundRule(features, excessMoneyLimitRules);
    }

    @Bean
    public GetExcessMoney getExcessMoney(
        ProfileService profileService,
        BalanceService balanceService,
        RateService rateService,
        Features features,
        GetExcessMoneyRefundRule getExcessMoneyRefundRule
    ) {

        return new GetExcessMoney(
            profileService,
            balanceService,
            rateService,
            features,
            getExcessMoneyRefundRule
        );
    }

    @Bean
    public static ExcessMoneyRefundRule getSingaporeExcessMoneyRefundRule(LimitProvider singaporeLimitProvider) {

        // For Singapore CST cannot cross 5k SGD at EOD for those without increased limits
        // owner: #apac-mature-markets-public
        return ExcessMoneyRefundRule.builder()
            .profileCountry(Country.SG)
            .profileTypes(Set.of(ProfileType.PERSONAL))
            .limitProvider(singaporeLimitProvider)
            .refundTime(RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
            .holdLimitBreachedNotificationTemplate(new SetExternalAccountOrUseAssetsToAvoidMcaRestriction())
            .nearHoldLimitNotificationConfig(
                new ExcessMoneyRefundRule.NearHoldLimitNotificationConfig(
                    new SetExternalAccountOrUseAssetsNearLimitSgpTemplate(),
                    Duration.ofDays(30),
                    BigDecimal.valueOf(0.9D)
                )
            )
            .mcaRestrictedNotificationTemplate(new SetExternalAccountOrUseAssetsToRestoreMca())
            .deactivationConfig(DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION)
            .build();
    }

    @Bean
    public static ExcessMoneyRefundRule getMalaysiaExcessMoneyRefundRule() {
        // For Malaysia CST cannot cross 20k RM at any point
        // owner: #apac-mature-markets-public
        return ExcessMoneyRefundRule.builder()
            .profileCountry(Country.MY)
            .profileTypes(Set.of(ProfileType.PERSONAL))
            .limitProvider(new DefaultLimitProvider(BigDecimal.valueOf(20_000), SiteCurrency.MYR, BigDecimal.valueOf(19_900)))
            .refundTime(RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Kuala_Lumpur")))
            .holdLimitBreachedNotificationTemplate(new SetExternalAccountToAvoidMcaRestriction())
            .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
            .deactivationConfig(DeactivationConfig.END_OF_MISSING_RECIPIENT_NOTIFICATION)
            .build();
    }

    @Bean
    public static ExcessMoneyRefundRule getJapanExcessMoneyRefundRule(
        LimitProvider japanLimitProvider
    ) {
        // For Japan, CST cannot hold more than 1M¥ for more than 30 days
        // owner: #apac-mature-markets-public
        return ExcessMoneyRefundRule.builder()
            .profileCountry(Country.JP)
            .profileTypes(Set.of(ProfileType.PERSONAL, ProfileType.BUSINESS))
            .limitProvider(japanLimitProvider)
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
