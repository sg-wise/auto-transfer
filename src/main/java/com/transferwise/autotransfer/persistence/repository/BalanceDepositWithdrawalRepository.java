package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.BalanceDepositWithdrawal;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

public interface BalanceDepositWithdrawalRepository extends CrudRepository<BalanceDepositWithdrawal, Long> {
	Optional<BalanceDepositWithdrawal> findFirstByWithdrawalTransactionIdOrderByIdDesc(Long withdrawalTransactionId);
	boolean existsByDepositTransferId(Long depositTransferId);
}