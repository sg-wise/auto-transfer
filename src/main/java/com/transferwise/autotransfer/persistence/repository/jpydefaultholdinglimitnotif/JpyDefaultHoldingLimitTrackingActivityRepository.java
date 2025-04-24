package com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif;

import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface JpyDefaultHoldingLimitTrackingActivityRepository extends CrudRepository<JpyDefaultHoldingLimitTrackingActivity, Long> {
    List<JpyDefaultHoldingLimitTrackingActivity> findAllByUserProfileId(Long profileId);

    @Query(
        "SELECT * " +
            "FROM jpy_default_holding_limit_tracking_activity activity " +
            "WHERE activity.user_profile_id = :userProfileId " +
            "ORDER BY GREATEST(COALESCE(activity.started_at, '1970-01-01T00:00:00Z'), COALESCE(activity.stopped_at, '1970-01-01T00:00:00Z')) DESC " +
            "LIMIT 1"
    )
    Optional<JpyDefaultHoldingLimitTrackingActivity> findLatestStartedOrStoppedActivity(
        @Param("userProfileId") Long userProfileId
    );

    @Query(
        "SELECT * " +
            "FROM jpy_default_holding_limit_tracking_activity activity " +
            "WHERE activity.user_profile_id = :userProfileId " +
            "AND activity.stopped_at IS NULL " +
            "ORDER BY activity.created_at DESC " +
            "LIMIT 1"
    )
    JpyDefaultHoldingLimitTrackingActivity findLatestNotStoppedActivity(@Param("userProfileId") Long userProfileId);

    @Query(
        "SELECT * " +
            "FROM jpy_default_holding_limit_tracking_activity activity " +
            "WHERE activity.started_at <= NOW() - INTERVAL '2 months' " +
            "AND activity.stopped_at IS NULL " +
            "AND activity.notification_sent_at IS NULL"
    )
    List<JpyDefaultHoldingLimitTrackingActivity> findAllNotStoppedAndNotificationNotSentActivityOlderThanTwoMonths();
}
