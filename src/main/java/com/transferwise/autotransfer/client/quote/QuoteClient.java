package com.transferwise.autotransfer.client.quote;

import com.transferwise.fx.payment.SiteCurrency;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface QuoteClient {
	Optional<QuoteResponse> newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount);

	@Getter
	@Setter
	@NoArgsConstructor
	class QuoteResponse {
		private Long id;
		private SiteCurrency source;
		private SiteCurrency target;
		private BigDecimal sourceAmount;
		private BigDecimal targetAmount;
		private BigDecimal rate;
		private BigDecimal fee;
		private String type;
		private Instant createdTime;
	}

	enum RateType {
		FIXED
	}

	@Data
	@Builder
	class QuoteRequest {
		private String sourceCurrency;
		private String targetCurrency;
		private long sourceAmount;
		private String rateType;
	}
}
