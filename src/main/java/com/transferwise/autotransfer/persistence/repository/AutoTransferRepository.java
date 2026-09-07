package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.AutoTransfer;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

public interface AutoTransferRepository extends PagingAndSortingRepository<AutoTransfer, Long>, CrudRepository<AutoTransfer, Long> {
	Optional<AutoTransfer> findFirstByTransferIdOrderByIdDesc(Long transferId);
	boolean existsAutoTransfersByProfileId(Long profileId);
	boolean existsByProfileIdAndFlowTypeAndSourceEventId(Long profileId, String flowType, String sourceEventId);
	Page<AutoTransfer> findByProfileIdAndFlowType(Long profileId, String flowType, Pageable pageable);
}
