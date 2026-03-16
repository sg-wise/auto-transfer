package com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking;

import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking;
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState;
import com.transferwise.autotransfer.persistence.repository.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class JpyLadUnusedFundsTrackingRecordService {

    private final JpyLadUnusedFundsTrackingRepository repository;

    public JpyLadUnusedFundsTracking startTracking(Long profileId) {
        closeAnyExistingOpenTrackings(profileId);

        JpyLadUnusedFundsTracking tracking = JpyLadUnusedFundsTracking.builder()
            .profileId(profileId)
            .state(JpyLadUnusedFundsTrackingState.TRACKING_STARTED)
            .build();

        repository.save(tracking);
        return tracking;
    }

    public void markFirstReminderSent(Long profileId) {
        JpyLadUnusedFundsTracking tracking = getOpenTrackingOrThrow(profileId);
        tracking.setState(JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT);
        repository.save(tracking);
    }

    public void markSecondReminderSent(Long profileId) {
        JpyLadUnusedFundsTracking tracking = getOpenTrackingOrThrow(profileId);
        tracking.setState(JpyLadUnusedFundsTrackingState.SECOND_REMINDER_SENT);
        repository.save(tracking);
    }

    public void closeTrackingMaxRemindersReached(Long profileId) {
        closeTracking(profileId, JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_MAX_REMINDERS);
    }

    public void closeTrackingFundsUsed(Long profileId) {
        closeTracking(profileId, JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_FUNDS_USED);
    }

    public void closeTrackingNewReceive(Long profileId) {
        Optional<JpyLadUnusedFundsTracking> openTracking = getOpenTrackingForProfileId(profileId);

        if (openTracking.isEmpty()) {
            log.info("No open tracking found for profile {} on NEW_RECEIVE. Skipping close operation.", profileId);
            return;
        }

        closeTrackingEntity(openTracking.get(), JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_NEW_RECEIVE);
    }

    public Optional<JpyLadUnusedFundsTracking> getOpenTrackingForProfileId(Long profileId) {
        List<JpyLadUnusedFundsTracking> openTrackings = repository.findOpenTrackingByProfileId(profileId);

        if (openTrackings.isEmpty()) {
            return Optional.empty();
        } else if (openTrackings.size() == 1) {
            return Optional.of(openTrackings.getFirst());
        } else {
            log.error("Data integrity violation: Multiple open tracking rows found for profile: {}", profileId);
            return Optional.of(openTrackings.getFirst());
        }
    }

    public boolean hasOpenTracking(Long profileId) {
        return !repository.findOpenTrackingByProfileId(profileId).isEmpty();
    }

    private JpyLadUnusedFundsTracking getOpenTrackingOrThrow(Long profileId) {
        return getOpenTrackingForProfileId(profileId)
            .orElseThrow(() -> new IllegalStateException("No open tracking found for profile: " + profileId));
    }

    private void closeTracking(Long profileId, JpyLadUnusedFundsTrackingState closedState) {
        JpyLadUnusedFundsTracking tracking = getOpenTrackingOrThrow(profileId);
        closeTrackingEntity(tracking, closedState);
    }

    private void closeAnyExistingOpenTrackings(Long profileId) {
        List<JpyLadUnusedFundsTracking> existingOpenTrackings = repository.findOpenTrackingByProfileId(profileId);

        if (!existingOpenTrackings.isEmpty()) {
            log.warn("Found {} existing open tracking(s) for profile {}. Closing them with TRACKING_STOPPED_NEW_RECEIVE.",
                existingOpenTrackings.size(), profileId);

            for (JpyLadUnusedFundsTracking existingTracking : existingOpenTrackings) {
                closeTrackingEntity(existingTracking, JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_NEW_RECEIVE);
            }
        }
    }

    private void closeTrackingEntity(JpyLadUnusedFundsTracking tracking, JpyLadUnusedFundsTrackingState closedState) {
        tracking.setState(closedState);
        tracking.setClosedAt(Instant.now());
        repository.save(tracking);
    }
}
