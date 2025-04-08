package com.transferwise.autotransfer.config.notification.warning;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.util.NumberFormatter;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;

@Slf4j
public class SetExternalAccountOrUseAssetsNearLimitSgpTemplate implements NearHoldLimitNotificationTemplate {

    private static final String NOTIFICATION_ID = "sg-hold-excess-money-restriction-alert";

    @Override
    public Notification fillWith(MoneyValue limit) {

        NumberFormatter formatter = new NumberFormatter();
        return new Notification(
            NOTIFICATION_ID,
            Map.of(
                "holdState", "NEAR_LIMIT",
                "limitAmount", formatter.twoDecimalPoint(limit.getValue())
            )
        );
    }
}
