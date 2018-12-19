package com.transferwise.autotransfer.client.quote;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import lombok.Builder;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

public interface QuoteClient {
	QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile);

	@Getter
	@Setter
	@NoArgsConstructor
	class QuoteResponse {
		private String id;
		private String sourceCurrency;
		private String targetCurrency;
		private BigDecimal sourceAmount;
		private BigDecimal targetAmount;
		private BigDecimal rate;
		private BigDecimal fee;
		private String type;
		private Instant createdTime;
	}

	@Data
	@Builder
	class QuoteRequest {
		private long user;
		private long profile;
		private String sourceCurrency;
		private String targetCurrency;
		private BigDecimal sourceAmount;
		private long targetAccountId;
	}
}
