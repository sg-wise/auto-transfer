package com.transferwise.autotransfer.client.paymentrequest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Optional;

public interface PaymentRequestClient {

	Optional<PaginatedPaymentRequestList> fetchLinkedPaymentRequestsByStatus(String linkedPaymentType, String linkedPaymentId, Status status);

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
	}

	enum Status {
		PAID
	}
}
