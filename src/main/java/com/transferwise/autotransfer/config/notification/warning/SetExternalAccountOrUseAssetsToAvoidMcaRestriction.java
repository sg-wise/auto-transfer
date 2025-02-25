package com.transferwise.autotransfer.config.notification.warning;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.util.NumberFormatter;
import lombok.extern.slf4j.Slf4j;
import java.util.Map;

@Slf4j
public class SetExternalAccountOrUseAssetsToAvoidMcaRestriction implements HoldLimitBreachedNotificationTemplate {

    private static final String notificationId = "sg-hold-excess-money-restriction-alert";

    @Override
    public Notification fillWith(ExcessMoney excessMoney, boolean hasExternalAccount) {
        NumberFormatter formatter = new NumberFormatter();

        String limitAmount = formatter.twoDecimalPoint(excessMoney.getTriggeredRule().getLimitAmount(excessMoney.getProfile()));

        log.info(
            "[EXCESS MONEY] sg-hold-excess-money-restriction-alert notification sent for profile {} with withdrawal amount as {} "
                + "{}, when excess amount in deposit currency was {} {}, the hold limit is {}, has external account {}",
            excessMoney.getProfile().getId(),
            excessMoney.getExcessAmountInLimitCurrency().getValue(), excessMoney.getExcessAmountInLimitCurrency().getCurrency(),
            excessMoney.getExcessAmount().getValue(), excessMoney.getExcessAmount().getCurrency(),
            limitAmount,
            hasExternalAccount);

        return new Notification(
            notificationId,
            Map.of(
                "holdState", "PRE",
                "withdrawAmount", formatter.twoDecimalPoint(excessMoney.getExcessAmountInLimitCurrency().getValue()),
                "limitAmount", limitAmount,
                "hasExternalAccount", hasExternalAccount
            )
        );
    }
}
