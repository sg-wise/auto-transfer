package com.transferwise.autotransfer.util;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import lombok.experimental.UtilityClass;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

@UtilityClass
public class ExcessMoneyUtil {
    // 11:15PM has been set as the current excess money flow runs at 11:30PM which will deactivate MCA if balance is above threshold
    private static final LocalTime EOD_REFUND_WINDOW_START = LocalTime.of(23, 15); // 11:15 PM at local TZ
    private static final String TIGER_BROKERS_CLIENT_ID = "tigerbrokers-cards";
    private static final Set<String> WISE_CLIENT_IDS = Set.of(
        "dc5bb8c8-4d15-4ba1-a0f8-e7930705c13f", "transferwise-toolbox", "2f671100-e5e7-4dd2-9e7b-529106a8040f",
            "transferwise-personal-tokens", "transferwise_ios", "transferwise_web", "08cb8364-dfda-40f9-9869-227e02d8d536",
            "2c2eb41e-8e94-46a2-862e-e67c0f242743", "5344755c-ec5d-40f1-b3bc-52e1628d4383", "8ca7ae25-93c5-42ae-8ab4-39de1e943d10",
            "a454b6a5-d636-43a6-82b5-563dc844dad5", "de317432-fcee-4e07-b170-0ece6e78f13b", "ea9da157-efbb-482d-8157-c4e8a9fae1d5", "acme"
    );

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

    public ZonedDateTime getNextEndOfDayRunTime(ZoneId zoneId) {
        final ZonedDateTime now = ZonedDateTime.now(ClockHolder.getClock().withZone(zoneId));
        final ZonedDateTime endOfDay = now.with(EOD_REFUND_WINDOW_START);
        return now.isAfter(endOfDay) ? endOfDay.plusDays(1) : endOfDay;
    }

    public boolean isProfileEnabledForSgHoldLimitRemediation(Profile profile) {
        return !TIGER_BROKERS_CLIENT_ID.equals(profile.getCreatorClientId());
    }

    public String getRemediationTaskType(Profile profile) {
        return Country.SG.countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code()) && !isPartner(profile.getCreatorClientId())
            ? TaskType.START_HOLD_LIMIT_REMEDIATION_DELAYED.name()
            : TaskType.START_HOLD_LIMIT_REMEDIATION.name();
    }

    public static boolean isPartner(String clientCreatorId) {
        return clientCreatorId != null
            && !WISE_CLIENT_IDS.contains(clientCreatorId);
    }
}
