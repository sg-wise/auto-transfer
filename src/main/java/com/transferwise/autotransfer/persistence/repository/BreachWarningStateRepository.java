package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.ControlName;
import com.transferwise.autotransfer.persistence.model.BreachWarningState;
import com.transferwise.common.domain.Country;
import org.springframework.data.repository.CrudRepository;

import java.time.Instant;
import java.util.List;

/**
 * Repository for breach warning state (pre-breach notifications).
 */
public interface BreachWarningStateRepository extends CrudRepository<BreachWarningState, Long> {

    /**
     * Find warnings due to send.
     * <p>
     * Used by warning notification cron job. Only queries ACTIVE warnings.
     *
     * @param timestamp Find warnings where next_warning_at <= timestamp
     * @param country Filter by country
     * @param controlName Filter by control type
     * @param status Only find warnings with this status
     * @return List of warnings due for notification
     */
    List<BreachWarningState> findByNextWarningAtBeforeAndCountryAndControlNameAndStatus(
        Instant timestamp,
        Country country,
        ControlName controlName,
        BreachWarningState.Status status
    );
}