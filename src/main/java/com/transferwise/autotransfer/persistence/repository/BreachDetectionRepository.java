package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.HoldLimitBreach;
import org.springframework.data.repository.CrudRepository;

/**
 * Repository for HoldLimitBreach entity used in the remediation framework.
 * <p>
 * Handles breach detection events that trigger country-specific remediation.
 * This is separate from the legacy HoldLimitBreachRepository which queries
 * the launchpad_task table for old hold limit breach tracking.
 */
public interface BreachDetectionRepository extends CrudRepository<HoldLimitBreach, Long> {
}