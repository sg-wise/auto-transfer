package com.transferwise.autotransfer.config.notification.holdlimitexceeded;

import com.transferwise.autotransfer.config.notification.Notification;
import com.transferwise.autotransfer.util.NumberFormatter;
import com.wise.urn.Platform;
import com.wise.urn.URN;
import com.wise.urn.domain.dynamicFlow.DynamicFlowUrnFactory;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class ActionRequiredToReleaseReservation implements HoldLimitExceededBalanceReservationNotificationTemplate {

    public static final String MY_NOTIFICATION_ID = "myr-limit-transfer-requires-action";
    public static final String SG_NOTIFICATION_ID = "sgd-limit-transfer-requires-action";

    @Override
    public Notification fillWith(HoldLimitExceededNotificationPayload notificationPayload) {
        NumberFormatter formatter = new NumberFormatter(false);

        URN urn = getUrn(
            Platform.web(),
            notificationPayload.getProfileId(),
            notificationPayload.getLaunchpadTaskId().toString(),
            notificationPayload.getTransferId()
        );

        // Build payload map in a null-tolerant way for backward compatibility with older tasks
        Map<String, Object> payload = new HashMap<>();
        payload.put("action_urn", "https://wise.com/app-link?urn=" + URLEncoder.encode(urn.toString(), StandardCharsets.UTF_8));
        payload.put("transfer", Map.of(
            "target", Map.of(
                "amount", formatter.twoDecimalPoint(notificationPayload.getReservationAmount()),
                "currency", notificationPayload.getReservationCurrency().getCode()
            )
        ));

        // Only add limitAmount and excessAmount if they are not null
        if (notificationPayload.getLimitAmount() != null) {
            payload.put("limitAmount", notificationPayload.getLimitAmount());
        }
        if (notificationPayload.getExcessAmount() != null) {
            payload.put("excessAmount", notificationPayload.getExcessAmount());
        }

        return new Notification(notificationPayload.getNotificationId(), payload);
    }

    private URN getUrn(Platform platform, Long profileId, String launchpadTaskId, Long transferId) {
        UriComponentsBuilder uriBuilder = UriComponentsBuilder
            .fromPath(String.format("/v1/profiles/%s/hold-limit-remediation/flow", profileId))
            .queryParam("launchpadTaskId", launchpadTaskId);
        if (transferId != null) {
            uriBuilder.queryParam("transferId", transferId);
        }
        return DynamicFlowUrnFactory.getForDynamicFlow(platform, uriBuilder.build().toUriString());
    }
}
