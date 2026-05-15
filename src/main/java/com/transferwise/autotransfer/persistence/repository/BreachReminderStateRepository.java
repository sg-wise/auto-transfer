package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.BreachReminderState;
import org.springframework.data.repository.CrudRepository;

import java.time.Instant;
import java.util.List;

/**
 * Repository for breach reminder state (post-breach notifications).
 */
public interface BreachReminderStateRepository extends CrudRepository<BreachReminderState, Long> {

    /**
     * Find reminders due to send.
     * <p>
     * Used by reminder notification cron job.
     *
     * @param timestamp Find reminders where next_reminder_at <= timestamp
     * @return List of reminders due for notification
     */
    List<BreachReminderState> findByNextReminderAtBefore(Instant timestamp);
}