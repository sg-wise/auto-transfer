package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.bss.BssClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.JpyLadUnusedFundsTrackingResetCommand;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent;
import com.transferwise.bankdetails.payment.api.event.Topics;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class BankDetailsPaymentStateChangeEventHandlingConfiguration {

    private final TaskConfigurationHelper taskConfigurationHelper;
    private final ProfileService profileService;
    private final Features features;
    private final BssClient bssClient;

    private static final String PAYMENT_STATE_REJECTED = "REJECTED";
    private static final String PAYMENT_STATE_COMPLETED = "COMPLETED";
    private static final String JPY_LAD_UNUSED_FUNDS_TRACKING_ENABLED = "jpy-lad-unused-funds-tracking-enabled";
    private static final String JPY_ZENGIN_SOURCE = "JPY_ZENGIN_JSON";

    @Bean
    public MessageBucket<String, byte[]> bankTransactionIssueEventWkpToTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "bankDetailsPaymentStateChange",
            Topics.PAYMENT_STATE_CHANGED,
            PaymentStateChangedEvent.class,
            this::shouldProcessPaymentStateChangeEvent,
            this::paymentStateChangedWkpTwTaskParamsProvider
        );
    }

    private UUID paymentStateChangedIdProviderWkp(PaymentStateChangedEvent event) {
        return UUID.nameUUIDFromBytes(event.getBankTransactionId().toString().getBytes());
    }

    private boolean shouldProcessPaymentStateChangeEvent(PaymentStateChangedEvent event) {
        return PAYMENT_STATE_REJECTED.equalsIgnoreCase(event.getState());
    }

    private WkpTwTaskParams<Object> paymentStateChangedWkpTwTaskParamsProvider(PaymentStateChangedEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.BANK_DETAILS_PAYMENT_REJECTED.name())
            .uniqueId(paymentStateChangedIdProviderWkp(event))
            .taskPayload(event)
            .build();
    }

    @Bean
    public MessageBucket<String, byte[]> paymentStateChangeToResetJpyLadUnusedFundsTrackingWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "paymentStateChangeToResetJpyLadUnusedFundsTracking",
            Topics.PAYMENT_STATE_CHANGED,
            PaymentStateChangedEvent.class,
            this::shouldResetJpyLadUnusedFundsTracking,
            this::paymentStateChangeToResetJpyLadUnusedFundsTrackingParamProvider
        );
    }

    private boolean shouldResetJpyLadUnusedFundsTracking(PaymentStateChangedEvent event) {
        Long profileId = event.getProfileId();
        Long bankTransactionId = event.getBankTransactionId();

        boolean isCompleted = isCompletedState(event);
        boolean isJpy = isJpyCurrency(event);
        boolean isJapanResident = isJapanProfile(event);
        Optional<String> source = bssClient.getSource(bankTransactionId);
        boolean isZenginReceive = source.map(JPY_ZENGIN_SOURCE::equals).orElse(false);
        boolean isFeatureEnabled = isFeatureEnabledForTracking(profileId);

        log.info("[JPY LAD Unused Funds Tracking - Shadow Mode] PaymentStateChangedEvent filtering: " +
            "profileId={}, bankTransactionId={}, source={}, isCompleted={}, isJpy={}, isJapanResident={}, isZenginReceive={}, isFeatureEnabled={}, " +
            "willEnqueueTask={}",
            profileId, bankTransactionId, source.orElse("null"), isCompleted, isJpy, isJapanResident, isZenginReceive, isFeatureEnabled,
            (isCompleted && isJpy && isJapanResident && isZenginReceive && isFeatureEnabled));

        return isCompleted && isJpy && isJapanResident && isZenginReceive && isFeatureEnabled;
    }

    private boolean isCompletedState(PaymentStateChangedEvent event) {
        return PAYMENT_STATE_COMPLETED.equalsIgnoreCase(event.getState());
    }

    private boolean isJpyCurrency(PaymentStateChangedEvent event) {
        SiteCurrency currency = event.getAmount().getCurrency();
        return SiteCurrency.JPY.equals(currency);
    }

    private boolean isJapanProfile(PaymentStateChangedEvent event) {
        Long profileId = event.getProfileId();
        Profile profile = profileService.getProfileById(profileId);
        Country profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code())
            .orElse(null);
        return Country.JP.equals(profileCountry);
    }

    private boolean isReceiveViaJpyZenginLad(PaymentStateChangedEvent event) {
        Long bankTransactionId = event.getBankTransactionId();
        Optional<String> source = bssClient.getSource(bankTransactionId);
        return source.map(JPY_ZENGIN_SOURCE::equals).orElse(false);
    }

    private boolean isFeatureEnabledForTracking(Long profileId) {
        return features.isEnabledForProfile(JPY_LAD_UNUSED_FUNDS_TRACKING_ENABLED, profileId);
    }

    private WkpTwTaskParams<Object> paymentStateChangeToResetJpyLadUnusedFundsTrackingParamProvider(PaymentStateChangedEvent event) {
        JpyLadUnusedFundsTrackingResetCommand command = new JpyLadUnusedFundsTrackingResetCommand(
            event.getProfileId()
        );

        return WkpTwTaskParams.builder()
            .taskType(TaskType.RESET_JPY_LAD_UNUSED_FUNDS_TRACKING.name())
            .uniqueId(UUID.nameUUIDFromBytes(("payment-reset-jpy-lad-unused-funds-tracking-" + event.getBankTransactionId()).getBytes()))
            .taskPayload(command)
            .build();
    }
}
