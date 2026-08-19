package com.transferwise.autotransfer.config;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.config.notification.restricted.McaRestrictedNotificationTemplate;
import com.transferwise.autotransfer.config.notification.warning.HoldLimitBreachedNotificationTemplate;
import com.transferwise.autotransfer.config.notification.warning.NearHoldLimitNotificationTemplate;
import com.transferwise.autotransfer.infrastructure.service.limits.LimitProvider;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Data
@Builder
public class ExcessMoneyRefundRule {

    @NonNull
    private Country profileCountry;

    @NonNull
    private Set<ProfileType> profileTypes;

    @NonNull
    private LimitProvider limitProvider;

    @NonNull
    private RefundTime refundTime;

    private boolean checkDuplicatePartnerPersonalProfiles;

    // Notification to be sent to customers holding in excess and without an external account
    private HoldLimitBreachedNotificationTemplate holdLimitBreachedNotificationTemplate;

    // Notification to be sent to customer when their MCA get restricted
    @NonNull
    private McaRestrictedNotificationTemplate mcaRestrictedNotificationTemplate;

    // Configuration for the notification to be sent to customers when they are close to the hold limit
    private NearHoldLimitNotificationConfig nearHoldLimitNotificationConfig;

    // For customer notification about their excess balance and upcoming auto refund. The schedule of this email is controlled by excessMoneyNotificationIntervals
    private String excessMoneyNotificationId;

    /*
    Intervals in which excessMoneyNotification(s) are sent. Durations are relative to the time of the deposit event that
    pushed the balance over the limit. The max duration allowed is the value of RefundTime.bufferPeriod, after which
    the money will be refunded.
     */
    private List<Duration> excessMoneyNotificationIntervals;

    private DeactivationConfig deactivationConfig;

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
        private Duration bufferPeriod;

        public static RefundTime refundImmediately() {
            return new RefundTime(RefundTime.RefundFrequency.IMMEDIATE, ZoneOffset.UTC, null);
        }

        public static RefundTime refundAtEodAtTimezone(ZoneId tz) {
            return new RefundTime(RefundTime.RefundFrequency.END_OF_DAY, tz, null);
        }

        public static RefundTime refundAfterBufferPeriod(Duration period, ZoneId tz) {
            return new RefundTime(RefundFrequency.POST_BUFFER_PERIOD, tz, period);
        }

        public enum RefundFrequency {
            END_OF_DAY,
            IMMEDIATE,
            POST_BUFFER_PERIOD
        }
    }

    @Data
    @AllArgsConstructor
    public static class NearHoldLimitNotificationConfig {
        @NonNull
        private NearHoldLimitNotificationTemplate nearHoldLimitNotificationTemplate;
        @NonNull
        private Duration timeBeforeResendingNotification;
        @NonNull
        private BigDecimal nearLimitThresholdFactor;
    }

    public static ExcessMoneyRefundRuleBuilder builder() {
        return new ExcessMoneyRefundRuleBuilderWithValidation();
    }

    private static class ExcessMoneyRefundRuleBuilderWithValidation extends ExcessMoneyRefundRuleBuilder {
        @Override
        public ExcessMoneyRefundRule build() {
            if (super.deactivationConfig != null && super.deactivationConfig.equals(DeactivationConfig.END_OF_BUFFER_PERIOD)) {
                Preconditions.checkArgument(
                    super.refundTime.refundFrequency == RefundTime.RefundFrequency.POST_BUFFER_PERIOD,
                    "RefundFreq should be post buffer period if deactivationConfig is end of buffer period."
                );
            }
            return super.build();
        }
    }

    public BigDecimal getLimitAmount(Profile profile) {
        return limitProvider.getLimitAmount(profile);
    }

    public BigDecimal getRemediationTriggerAmount(Profile profile) {
        return limitProvider.getRemediationTriggerAmount(profile);
    }

    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        return limitProvider.getTargetBalanceAmountAfterExcessRefund(profile);
    }

    public SiteCurrency getLimitCurrency() {
        return limitProvider.getLimitCurrency();
    }
}
