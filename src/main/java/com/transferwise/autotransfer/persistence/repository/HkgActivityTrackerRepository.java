package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.HkgActivityTracker;
import org.springframework.data.repository.CrudRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Repository for Hong Kong activity tracker.
 */
public interface HkgActivityTrackerRepository extends CrudRepository<HkgActivityTracker, Long> {

    Optional<HkgActivityTracker> findByProfileId(Long profileId);

    /**
     * Find profiles with last activity before given timestamp.
     * <p>
     * Used by cron jobs to detect warning/breach thresholds.
     *
     * @param timestamp Find profiles inactive since this time
     * @return List of activity logs with activity before timestamp
     */
    List<HkgActivityTracker> findByLastActivityAtBefore(Instant timestamp);
}
