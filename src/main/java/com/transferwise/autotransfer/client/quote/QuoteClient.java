package com.transferwise.autotransfer.client.quote;

import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface QuoteClient {
	String CONVERSION_PAYMENT_METHOD = "BALANCE";
	String BALANCE_PAYIN_METHOD = "BALANCE";

	QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal sourceAmount, Profile profile);
	QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal sourceAmount, Profile profile, ConfigurationOverrides quoteConfigurationOverrides);
	QuoteResponse newQuoteWithRecipient(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal amount, Profile profile, Long recipientId, QuoteType type, ConfigurationOverrides quoteConfigurationOverrides);
	QuoteResponse newQuoteWithTargetAmount(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal targetAmount, Profile profile, Long recipientId, QuoteType type, ConfigurationOverrides quoteConfigurationOverrides);
	QuoteResponse newQuoteForConversion(SiteCurrency sourceCurrency, SiteCurrency targetCurrency, BigDecimal sourceAmount, Long profileId, Long userId, QuoteType type, ConfigurationOverrides quoteConfigurationOverrides);

	@Getter
	@Setter
	@NoArgsConstructor
	@AllArgsConstructor
	class QuoteResponse {
		private String id;
		private Instant createdTime;
		private Long profile;
		private BigDecimal rate;
		private BigDecimal guaranteedTargetRateFluctuationBuffer;
		private List<PaymentOptionResponse> paymentOptions;
	}

	@Getter
	@Setter
	@NoArgsConstructor
	@AllArgsConstructor
	class PaymentOptionResponse {
		private boolean disabled;
		private String payIn;
		private String payOut;
		private BigDecimal sourceAmount;
		private SiteCurrency sourceCurrency;
		private BigDecimal targetAmount;
		private SiteCurrency targetCurrency;
		private FeeResponse fee;
		private ErrorResponse disabledReason;
	}

	@Getter
	@Setter
	@NoArgsConstructor
	@AllArgsConstructor
	class ErrorResponse {
		private String code;
		private String message;
		private String path;
		private List<Object> arguments;
	}

	@Getter
	@Setter
	@NoArgsConstructor
	@AllArgsConstructor
	class FeeResponse {
		private BigDecimal total;
	}

	enum QuoteType {
		REGULAR, OPS, RECEIVE, SPOT
	}

	@Data
	@Builder
	@JsonInclude(JsonInclude.Include.NON_NULL)
	class QuoteRequest {
		private long user;
		private long profile;
		private String sourceCurrency;
		private String targetCurrency;
		private BigDecimal sourceAmount;
		private BigDecimal targetAmount;
		private long targetAccount;
		private QuoteType type;
		private boolean amountLimits;
		private String payInMethod;
		private String preferredPayIn;
	}

	@Data
	@Builder
	class ConversionQuoteRequest {
		private long user;
		private long profile;
		private String sourceCurrency;
		private String targetCurrency;
		private BigDecimal sourceAmount;
		private QuoteType type;
		private boolean amountLimits;
        @Builder.Default
        private String payInMethod = CONVERSION_PAYMENT_METHOD;
        @Builder.Default
        private String payOut = CONVERSION_PAYMENT_METHOD;
        @Builder.Default
        private String preferredPayIn = CONVERSION_PAYMENT_METHOD;
        @Builder.Default
        private boolean guaranteedTargetAmount = false;
	}

	@Data
	@Builder
	class ConfigurationOverrides {
		private boolean hasAmountLimits;
		// Sets the quote payin method. Public-transfer passes it to ADS recipient validation.
		private String payInMethod;

		public static ConfigurationOverrides withOverrides() {
			return builder().hasAmountLimits(false).build();
		}

		public static ConfigurationOverrides noOverrides() {
			return builder().hasAmountLimits(true).build();
		}

	}
}
