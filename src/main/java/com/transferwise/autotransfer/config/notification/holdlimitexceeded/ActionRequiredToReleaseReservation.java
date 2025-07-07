package com.transferwise.autotransfer.config.notification.holdlimitexceeded;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.util.NumberFormatter;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.urn.Platform;
import com.wise.urn.URN;
import com.wise.urn.domain.dynamicFlow.DynamicFlowUrnFactory;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class ActionRequiredToReleaseReservation implements HoldLimitExceededBalanceReservationNotificationTemplate {

    private static final String notificationId = "myr-limit-transfer-requires-action";

    @Override
    public Notification fillWith(Long profileId, Long launchpadTaskId, BigDecimal reservationAmount, SiteCurrency reservationCurrency) {
        NumberFormatter formatter = new NumberFormatter(false);

        URN urn = getUrn(Platform.web(), profileId, launchpadTaskId.toString());

        return new Notification(
            notificationId,
            Map.of(
                "action_urn", "https://wise.com/app-link?urn=" + URLEncoder.encode(urn.toString(), StandardCharsets.UTF_8),
                "transfer", Map.of(
                    "target", Map.of(
                        "amount", formatter.twoDecimalPoint(reservationAmount),
                        "currency", reservationCurrency.getCode()
                    )
                )
            ));
    }

    private URN getUrn(Platform platform, Long profileId, String id) {
        return DynamicFlowUrnFactory.getForDynamicFlow(platform,
            UriComponentsBuilder
                .fromPath(String.format("/v1/profiles/%s/hold-limit-remediation/flow", profileId))
                .queryParam("launchpadTaskId", id)
                .build().toUriString());
    }
}
