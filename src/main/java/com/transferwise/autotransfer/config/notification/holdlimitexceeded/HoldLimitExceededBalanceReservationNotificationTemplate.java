package com.transferwise.autotransfer.config.notification.holdlimitexceeded;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.fx.payment.SiteCurrency;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

public interface HoldLimitExceededBalanceReservationNotificationTemplate {
    Notification fillWith(HoldLimitExceededNotificationPayload notificationPayload);

    @Data
    @Builder
    class HoldLimitExceededNotificationPayload {
        private Long profileId;
        private Long userId;
        private Long launchpadTaskId;
        private Long transferId;
        private BigDecimal reservationAmount;
        private SiteCurrency reservationCurrency;
        private AmountInformationPayload excessAmount;
        private AmountInformationPayload limitAmount;
        private String notificationId;
    }

}
