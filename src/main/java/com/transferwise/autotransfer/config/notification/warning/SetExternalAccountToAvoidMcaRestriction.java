package com.transferwise.autotransfer.config.notification.warning;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.util.RoundNumberFormatter;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;

import java.util.Map;

public class SetExternalAccountToAvoidMcaRestriction implements HoldLimitBreachedNotificationTemplate {
    private static final String notificationId = "balance-limit-exceed-reminder";

    @Override
    public Notification fillWith(ExcessMoney excessMoney) {
        RoundNumberFormatter formatter = new RoundNumberFormatter();
        MoneyValue excessAmount = excessMoney.getExcessAmount();
        Profile profile = excessMoney.getProfile();

        return new Notification(
            notificationId,
            Map.of(
                "excessAmount", Map.of(
                    "amount", formatter.format(excessAmount.getValue()),
                    "currency", excessAmount.getCurrency().getCode()
                ),
                "locale", profile.getAddress().getCountryIso2Code()
            )
        );
    }
}
