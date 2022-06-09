package com.transferwise.autotransfer.persistence.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;

import java.time.LocalDateTime;

@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class BalanceDepositWithdrawal {
	@Id
	private Long id;

	private long depositTransferId;

	private long withdrawalTransactionId;

	@CreatedDate
	private LocalDateTime createdAt;
}