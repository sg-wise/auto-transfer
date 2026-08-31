package com.transferwise.autotransfer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AutoTransferCreatedEvent {

	@NonNull
	private String eventId;

	@NonNull
	private Long profileId;

	@NonNull
	private Source source;

	@NonNull
	private CreatedTransfer createdTransfer;

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	@Builder
	public static class Source {
		@NonNull
		private SourceType sourceType;
		@NonNull
		private Map<String, String> sourceMetadata;
	}

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	@Builder
	public static class CreatedTransfer {
		@NonNull
		private Long id;
		@NonNull
		private String sourceCurrency;
		@NonNull
		private String targetCurrency;
		@NonNull
		private Long targetRecipientId;
		@NonNull
		private String quoteUuid;
	}

	public enum SourceType {
		BALANCE_DEPOSIT_EVENT,
		API_REQUEST
	}
}
