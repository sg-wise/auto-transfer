package com.transferwise.autotransfer.utils;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Address;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.wise.balance.interfaces.vo.MoneyValue;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Set;

public class ExcessMoneyStub {
    public static ExcessMoney build(Long profileId) {
        Profile profile = new PersonalProfile();
        profile.setId(profileId);
        profile.setAddress(Address.builder().countryIso2Code(Country.SG.countryISO2code()).countryIso3Code(Country.SG.countryISO3code()).build());

        ExcessMoneyRefundRule rule = ExcessMoneyRefundRule.builder()
            .limitAmount(BigDecimal.valueOf(5020))
            .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
            .profileCountry(Country.SG)
            .profileTypes(Set.of(ProfileType.PERSONAL))
            .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
            .limitCurrency(SiteCurrency.SGD)
            .mcaDeactivatedNotificationId("a-notification-id")
            .build();

        return new ExcessMoney(
            rule,
            new MoneyValue(BigDecimal.ONE, SiteCurrency.SGD),
            profile
        );
    }

    public static ExcessMoney build(Profile profile) {
        ExcessMoneyRefundRule rule = ExcessMoneyRefundRule.builder()
            .limitAmount(BigDecimal.valueOf(5020))
            .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
            .profileCountry(Country.SG)
            .profileTypes(Set.of(ProfileType.PERSONAL))
            .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
            .limitCurrency(SiteCurrency.SGD)
            .mcaDeactivatedNotificationId("a-notification-id")
            .build();

        return new ExcessMoney(
            rule,
            new MoneyValue(BigDecimal.ONE, SiteCurrency.SGD),
            profile
        );
    }
}
