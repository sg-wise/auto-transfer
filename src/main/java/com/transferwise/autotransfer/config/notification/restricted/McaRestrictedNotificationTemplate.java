package com.transferwise.autotransfer.config.notification.restricted;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;

public interface McaRestrictedNotificationTemplate {
    Notification fillWith(ExcessMoney excessMoney, boolean hasExternalAccount);
}
