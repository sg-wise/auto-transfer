package com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking;

import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking;
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class JpyLadUnusedFundsReminderService {

    private final JpyLadUnusedFundsTrackingRecordService trackingRecordService;
    private final INotificationServiceClient notificationServiceClient;
    private final ProfileService profileService;
    private final BalanceService balanceService;

    private static final String REMINDER_NOTIFICATION_ID = "jpy-limit-exceed-reminder";

    public void execute(Long profileId) {
        JpyLadUnusedFundsTracking tracking = trackingRecordService.getOpenTrackingForProfileId(profileId)
            .orElseThrow(() -> new IllegalStateException("No open tracking found for profile: " + profileId));

        JpyLadUnusedFundsTrackingState currentState = tracking.getState();
        sendReminderEmail(profileId);
        updateTrackingState(profileId, currentState);
    }

    private void sendReminderEmail(Long profileId) {
        Profile profile = profileService.getProfileById(profileId);
        MoneyValue balance = getProfileBalance(profileId, profile);
        CreateMessageCommand command = buildReminderNotificationCommand(profileId, profile, balance);
        log.info("Sending email notification for profileId: {}, notificationId: {}, balance: {} {}",
            profileId, REMINDER_NOTIFICATION_ID, balance.getValue(), balance.getCurrency().getCode());
        notificationServiceClient.sendNotification(command);
    }

    private MoneyValue getProfileBalance(Long profileId, Profile profile) {
        SiteCurrency profileCurrency = getProfileCurrency(profile);
        return balanceService.getTotalBalanceValue(profileId, profileCurrency)
            .orElse(new MoneyValue(BigDecimal.ZERO, profileCurrency));
    }

    private SiteCurrency getProfileCurrency(Profile profile) {
        Country profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code())
            .orElseThrow(() -> new IllegalStateException("Invalid country ISO3 code: " + profile.getAddress().getCountryIso3Code()));
        return SiteCurrency.findByAlpha3Code(profileCountry.currencyCode());
    }

    private CreateMessageCommand buildReminderNotificationCommand(Long profileId, Profile profile, MoneyValue totalBalanceAmountInProfileCurrency) {
        Map<String, Object> payload = buildNotificationPayload(totalBalanceAmountInProfileCurrency);

        return CreateMessageCommand.builder()
            .notificationId(REMINDER_NOTIFICATION_ID)
            .profileId(profileId)
            .userId(profile.getUserId())
            .payload(payload)
            .build();
    }

    private Map<String, Object> buildNotificationPayload(MoneyValue balance) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("amount", balance.getValue());
        payload.put("currency", balance.getCurrency().getCode());
        return payload;
    }

    private void updateTrackingState(Long profileId, JpyLadUnusedFundsTrackingState currentState) {
        switch (currentState) {
            case TRACKING_STARTED:
                trackingRecordService.markFirstReminderSent(profileId);
                log.info("Updated profile {} to FIRST_REMINDER_SENT", profileId);
                break;
            case FIRST_REMINDER_SENT:
                trackingRecordService.markSecondReminderSent(profileId);
                log.info("Updated profile {} to SECOND_REMINDER_SENT", profileId);
                break;
            case SECOND_REMINDER_SENT:
                trackingRecordService.closeTrackingMaxRemindersReached(profileId);
                log.info("Closed tracking for profile {} with TRACKING_STOPPED_MAX_REMINDERS", profileId);
                break;
            default:
                throw new IllegalStateException("Unexpected state for sending reminder: " + currentState);
        }
    }
}
