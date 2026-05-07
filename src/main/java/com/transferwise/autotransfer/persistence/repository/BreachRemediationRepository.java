package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.BreachRemediation;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

/**
 * Repository for BreachRemediation entities.
 */
public interface BreachRemediationRepository extends CrudRepository<BreachRemediation, Long> {

    Optional<BreachRemediation> findByHoldLimitBreachId(Long holdLimitBreachId);
}