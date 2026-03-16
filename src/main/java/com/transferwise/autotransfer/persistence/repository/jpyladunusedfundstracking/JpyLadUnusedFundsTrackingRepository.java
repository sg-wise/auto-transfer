package com.transferwise.autotransfer.persistence.repository.jpyladunusedfundstracking;

import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking;
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

public interface JpyLadUnusedFundsTrackingRepository extends CrudRepository<JpyLadUnusedFundsTracking, Long> {

    @Query(
        "SELECT * " +
            "FROM jpy_lad_unused_funds_tracking " +
            "WHERE profile_id = :profileId " +
            "AND closed_at IS NULL " +
            "ORDER BY started_at DESC"
    )
    List<JpyLadUnusedFundsTracking> findOpenTrackingByProfileId(@Param("profileId") Long profileId);

    @Query(
        "SELECT * " +
            "FROM jpy_lad_unused_funds_tracking " +
            "WHERE state = :state " +
            "AND closed_at IS NULL " +
            "AND started_at <= :threshold " +
            "ORDER BY started_at ASC"
    )
    List<JpyLadUnusedFundsTracking> findTrackingNeedingReminderByState(
        @Param("state") JpyLadUnusedFundsTrackingState state,
        @Param("threshold") Instant threshold
    );
}
