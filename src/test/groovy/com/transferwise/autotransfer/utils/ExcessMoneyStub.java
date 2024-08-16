package com.transferwise.autotransfer.utils;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountToRestoreMca;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.wise.balance.interfaces.vo.MoneyValue;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.Set;

public class ExcessMoneyStub {
    public static ExcessMoney build(Profile profile) {
        ExcessMoneyRefundRule rule = ExcessMoneyRefundRule.builder()
            .limitAmount(BigDecimal.valueOf(5000))
            .targetBalanceAmountAfterExcessRefund(BigDecimal.valueOf(5000))
            .profileCountry(Country.SG)
            .profileTypes(Set.of(ProfileType.PERSONAL))
            .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
            .limitCurrency(SiteCurrency.SGD)
            .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
            .build();

        return new ExcessMoney(
            rule,
            new MoneyValue(BigDecimal.ONE, SiteCurrency.SGD),
            new MoneyValue(BigDecimal.ONE, SiteCurrency.SGD),
            profile
        );
    }
}
