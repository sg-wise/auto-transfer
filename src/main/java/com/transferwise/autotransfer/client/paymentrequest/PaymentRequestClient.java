package com.transferwise.autotransfer.client.paymentrequest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRequestClient {

	Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequestsByStatus(String linkedPaymentType, String linkedPaymentId, Status status);

	Optional<PayerValue> fetchPayer(String payerId);

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class PaginatedPaymentRequestList {
		private List<PaymentRequestValue> content;
	}

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class PaymentRequestValue {
		private String id;
		private Long profileId;
		private String reference;
		private PayerSummary payer;
	}

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class PayerSummary {
		private String id;
	}

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class PayerValue {
			private UUID id;

			private String name;

			private String address;
	}

	enum Status {
		COMPLETED
	}
}
