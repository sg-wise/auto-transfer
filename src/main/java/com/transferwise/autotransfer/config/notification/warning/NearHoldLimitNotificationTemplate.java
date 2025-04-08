package com.transferwise.autotransfer.config.notification.warning;

import com.transferwise.autotransfer.config.notification.Notification;
import com.wise.balance.interfaces.vo.MoneyValue;

public interface NearHoldLimitNotificationTemplate {
    Notification fillWith(MoneyValue limit);
}
