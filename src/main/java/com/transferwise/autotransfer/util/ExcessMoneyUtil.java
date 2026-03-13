package com.transferwise.autotransfer.util;

import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import lombok.experimental.UtilityClass;

import java.time.LocalTime;
import java.time.ZonedDateTime;

@UtilityClass
public class ExcessMoneyUtil {
    private static final LocalTime EOD_REFUND_WINDOW_START = LocalTime.of(23, 30); // 11:30 PM at local TZ
    private static final String TIGER_BROKERS_CLIENT_ID = "tigerbrokers-cards";

    public ZonedDateTime getExcessMoneyTaskRunTime(ExcessMoneyRefundRule.RefundTime refundTime) {

        ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock().withZone(refundTime.getRefundTimeZone()));
        LocalTime localTimeNow = now.toLocalTime();

        if (refundTime.getRefundFrequency() == ExcessMoneyRefundRule.RefundTime.RefundFrequency.IMMEDIATE
            || localTimeNow.isAfter(EOD_REFUND_WINDOW_START)) {
            return now;
        }

        return now
            .withHour(EOD_REFUND_WINDOW_START.getHour())
            .withMinute(EOD_REFUND_WINDOW_START.getMinute())
            .withSecond(EOD_REFUND_WINDOW_START.getSecond())
            .withNano(0);
    }

    public boolean isProfileEnabledForSgHoldLimitRemediation(Profile profile, Features features) {
        return !TIGER_BROKERS_CLIENT_ID.equals(profile.getCreatorClientId())
            && features.assignForProfile(Feature.SG_HOLD_LIMIT_REMEDIATION_FEATURE, profile.getId());
    }

    public String getRemediationTaskType(Profile profile) {
        return Country.SG.countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code())
            ? TaskType.START_HOLD_LIMIT_REMEDIATION_DELAYED.name()
            : TaskType.START_HOLD_LIMIT_REMEDIATION.name();
    }
}
