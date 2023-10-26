package com.transferwise.autotransfer.config.notification.restricted;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;

import java.util.Map;

public class SetExternalAccountOrUseAssetsToRestoreMca implements McaRestrictedNotificationTemplate {
    private static final String notificationId = "sg-hold-excess-money-restriction-alert";

    @Override
    public Notification fillWith(ExcessMoney excessMoney) {
        return new Notification(
            notificationId,
            Map.of(
                "holdState", "POST",
                "withdrawAmount", excessMoney.getExcessAmount().getValue()
            )
        );
    }
}
