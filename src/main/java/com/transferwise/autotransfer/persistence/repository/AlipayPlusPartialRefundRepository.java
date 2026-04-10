package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.AlipayPlusPartialRefund;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;

public interface AlipayPlusPartialRefundRepository extends CrudRepository<AlipayPlusPartialRefund, Long> {
    Optional<AlipayPlusPartialRefund> findByRefundRequestId(String refundRequestId);
}
