package com.transferwise.autotransfer.client.payoutcoordinator;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import java.math.BigDecimal;
import java.util.List;

public interface PayoutCoordinatorClient {

	List<PayoutInstructionDto> getPayoutInstructionsByFlow(FlowType flowType, Long flowId);

	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	class PayoutInstructionDto {
		@NonNull
		private Long id;

		@NonNull
		private String state;

		@NonNull
		private BigDecimal amount;

		@NonNull
		private String currencyCode;

		@NonNull
		private String transferMethod;
	}

	enum FlowType {
		TARGET
	}

	enum State {
		TRANSFERRED,
		BOUNCED_BACK
	}
}