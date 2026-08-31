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
public class AutoTransfer {
	@Id
	private Long id;

	private String sourceEventType;
	private String sourceEventId;
	private String sourceEventMetadata;
	private String flowType;
	private Long transferId;
	private Long profileId;

	@CreatedDate
	private LocalDateTime createdAt;

	public enum FlowType {
		RECEIVE_ONLY_PAYOUT,
		INDIA_IN_PERSON_KYC_DEFERRED_TOPUP
	}

	public enum SourceEventType {
		BALANCE_DEPOSIT_EVENT,
		API_REQUEST
	}
}
