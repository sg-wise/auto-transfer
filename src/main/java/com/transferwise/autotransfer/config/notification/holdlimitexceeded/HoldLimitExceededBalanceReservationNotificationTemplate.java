package com.transferwise.autotransfer.config.notification.holdlimitexceeded;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.fx.payment.SiteCurrency;
import java.math.BigDecimal;

public interface HoldLimitExceededBalanceReservationNotificationTemplate {
    Notification fillWith(Long profileId, Long launchpadTaskId, BigDecimal reservationAmount, SiteCurrency reservationCurrency);

}
