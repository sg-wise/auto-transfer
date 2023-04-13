package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.MCADeactivationLog;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

public interface MCADeactivationLogRepository extends CrudRepository<MCADeactivationLog, Long> {
    Optional<MCADeactivationLog> findFirstByProfileIdOrderByCreatedAtDesc(Long profileId);
}
