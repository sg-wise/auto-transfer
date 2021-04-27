package com.transferwise.autotransfer.config;

import com.google.common.base.Preconditions;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.ProfileType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NonNull;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;

@Data
@Builder
public class ExcessMoneyRefundRule {

    @NonNull
    private Country profileCountry;

    @NonNull
    private Set<ProfileType> profileTypes;

    @NonNull
    private SiteCurrency limitCurrency;

    @NonNull
    private BigDecimal limitAmount;

    @NonNull
    private BigDecimal targetBalanceAmountAfterExcessRefund;

    @NonNull
    private RefundTime refundTime;

    private String missingExcessRecipientNotificationId;

    private String excessMoneyNotificationId;

    private Set<Duration> excessMoneyNotificationIntervals;


    // if includeProfilesWithFeature is present, only profiles tagged with the feature will be subjected to the limit
    // if both exclude & include features are present, exclude feature takes precedence.
    @Builder.Default
    private Optional<String> includeProfilesWithFeature = Optional.empty();
    @Builder.Default
    private Optional<String> excludeProfilesWithFeature = Optional.empty();

    @Data
    @AllArgsConstructor
    public static class RefundTime {

        private RefundTime.RefundFrequency refundFrequency;
        private ZoneId refundTimeZone;
        private Period bufferPeriod;

        public static RefundTime refundImmediately() {
            return new RefundTime(RefundTime.RefundFrequency.IMMEDIATE, ZoneOffset.UTC, null);
        }

        public static RefundTime refundAtEodAtTimezone(ZoneId tz) {
            return new RefundTime(RefundTime.RefundFrequency.END_OF_DAY, tz, null);
        }

        public static RefundTime refundAfterBufferPeriod(Period period, ZoneId tz) {
            return new RefundTime(RefundFrequency.POST_BUFFER_PERIOD, tz, period);
        }

        public enum RefundFrequency {
            END_OF_DAY,
            IMMEDIATE,
            POST_BUFFER_PERIOD
        }
    }

    public static ExcessMoneyRefundRuleBuilder builder() {
        return new ExcessMoneyRefundRuleBuilderWithValidation();
    }

    private static class ExcessMoneyRefundRuleBuilderWithValidation extends ExcessMoneyRefundRuleBuilder {
        @Override
        public ExcessMoneyRefundRule build() {
            Preconditions.checkArgument(
                super.limitAmount.compareTo(super.targetBalanceAmountAfterExcessRefund) >= 0,
                "targetBalanceAmountAfterExcessRefund should be less than or equal to limitAmount");
            return super.build();
        }
    }
}
