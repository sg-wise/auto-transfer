package com.transferwise.autotransfer.config.notification.warning;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.util.RoundNumberFormatter;

import java.util.Map;

public class SetExternalAccountOrUseAssetsToAvoidMcaRestriction implements HoldLimitBreachedNotificationTemplate {
    private static final String notificationId = "sg-hold-excess-money-restriction-alert";

    @Override
    public Notification fillWith(ExcessMoney excessMoney) {
        RoundNumberFormatter formatter = new RoundNumberFormatter();

        return new Notification(
            notificationId,
            Map.of(
                "holdState", "PRE",
                "withdrawAmount", formatter.format(excessMoney.getExcessAmount().getValue())
            )
        );
    }
}
