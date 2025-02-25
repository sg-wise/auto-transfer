package com.transferwise.autotransfer.config.notification.restricted;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;

import java.util.Map;

public class SetExternalAccountToRestoreMca implements McaRestrictedNotificationTemplate {
    private static final String notificationId = "balance-limit-account-restricted";

    @Override
    public Notification fillWith(ExcessMoney excessMoney, boolean hasExternalAccount) {

        return new Notification(
            notificationId,
            Map.of(
                "locale", excessMoney.getProfile().getAddress().getCountryIso2Code()
            )
        );
    }
}
