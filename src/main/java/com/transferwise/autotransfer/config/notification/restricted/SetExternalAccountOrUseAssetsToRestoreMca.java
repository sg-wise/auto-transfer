package com.transferwise.autotransfer.config.notification.restricted;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.util.NumberFormatter;

import java.util.Map;

public class SetExternalAccountOrUseAssetsToRestoreMca implements McaRestrictedNotificationTemplate {
    private static final String notificationId = "sg-hold-excess-money-restriction-alert";

    @Override
    public Notification fillWith(ExcessMoney excessMoney) {
        NumberFormatter formatter = new NumberFormatter();

        return new Notification(
            notificationId,
            Map.of(
                "holdState", "POST",
                "withdrawAmount", formatter.twoDecimalPoint(excessMoney.getExcessAmount().getValue()),
                "limitAmount", formatter.twoDecimalPoint(excessMoney.getTriggeredRule().getLimitAmount(excessMoney.getProfile()))
            )
        );
    }


}
