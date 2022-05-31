package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

public interface AutoTransferRepository extends CrudRepository<AutoTransfer, Long> {
	Optional<AutoTransfer> findFirstByTransferIdOrderByCreatedAtDesc(Long transferId);
}