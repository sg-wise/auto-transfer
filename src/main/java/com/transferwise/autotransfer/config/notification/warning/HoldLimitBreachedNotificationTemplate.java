package com.transferwise.autotransfer.config.notification.warning;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;

public interface HoldLimitBreachedNotificationTemplate {
    Notification fillWith(ExcessMoney excessMoney, boolean hasExternalAccount);
}
