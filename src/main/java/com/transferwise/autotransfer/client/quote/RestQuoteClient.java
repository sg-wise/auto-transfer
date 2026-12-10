package com.transferwise.autotransfer.client.quote;

import com.transferwise.common.servicecomms.ServiceCallManager;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import java.math.BigDecimal;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@Component
@RequiredArgsConstructor
class RestQuoteClient implements QuoteClient {

  private static final String CREATE_QUOTE_V2_URL = "/internal/v2/quotes/";
  private static final Duration TIMEOUT = Duration.ofSeconds(6);
  private static final Duration PER_TRY_TIMEOUT = Duration.ofSeconds(2);

  @Qualifier("quoteWebClient")
  private final WebClient webClient;
  private final ServiceCallManager serviceCallManager;

  @Override
  public QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency,
      BigDecimal amount, Profile profile) {
    return newQuote(sourceCurrency, targetCurrency, amount, profile, ConfigurationOverrides.noOverrides());
  }

  @Override
  public QuoteResponse newQuote(SiteCurrency sourceCurrency, SiteCurrency targetCurrency,
      BigDecimal amount, Profile profile, ConfigurationOverrides quoteConfigurationOverrides) {
    return newQuoteWithRecipient(sourceCurrency, targetCurrency, amount, profile, null, null, quoteConfigurationOverrides);
  }

  @Override
  public QuoteResponse newQuoteWithRecipient(SiteCurrency sourceCurrency,
      SiteCurrency targetCurrency, BigDecimal amount, Profile profile, Long recipientId,
      QuoteType type, ConfigurationOverrides quoteConfigurationOverrides) {

    var requestBuilder = QuoteRequest.builder()
        .profile(profile.getId())
        .user(profile.getUserId())
        .sourceCurrency(sourceCurrency.getCode())
        .targetCurrency(targetCurrency.getCode())
        .sourceAmount(amount)
        .amountLimits(quoteConfigurationOverrides.isHasAmountLimits())
        .payInMethod(quoteConfigurationOverrides.getPayInMethod())
        .preferredPayIn(quoteConfigurationOverrides.getPayInMethod());
    if (recipientId != null) {
      requestBuilder.targetAccount(recipientId);
    }
    if (type != null) {
      requestBuilder.type(type);
    }
    var quoteRequest = requestBuilder.build();
    log.info("QuoteRequest: {}", quoteRequest);

    return executeQuoteRequest(quoteRequest);
  }

  @Override
  public QuoteResponse newQuoteWithTargetAmount(SiteCurrency sourceCurrency,
      SiteCurrency targetCurrency, BigDecimal targetAmount, Profile profile, Long recipientId,
      QuoteType type, ConfigurationOverrides quoteConfigurationOverrides) {

    var requestBuilder = QuoteRequest.builder()
        .profile(profile.getId())
        .user(profile.getUserId())
        .sourceCurrency(sourceCurrency.getAlpha3Code())
        .targetCurrency(targetCurrency.getAlpha3Code())
        .targetAmount(targetAmount)
        .amountLimits(quoteConfigurationOverrides.isHasAmountLimits())
        .payInMethod(quoteConfigurationOverrides.getPayInMethod())
        .preferredPayIn(quoteConfigurationOverrides.getPayInMethod());
    if (recipientId != null) {
      requestBuilder.targetAccount(recipientId);
    }
    if (type != null) {
      requestBuilder.type(type);
    }
    var quoteRequest = requestBuilder.build();
    log.info("QuoteRequest with targetAmount: {}", quoteRequest);

    return executeQuoteRequest(quoteRequest);
  }

  private QuoteResponse executeQuoteRequest(QuoteRequest quoteRequest) {
    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .endpointName("QuoteClient.newQuote")
        .asIdempotent(false)
        .toContext()
        .execute(
            () -> webClient.post().uri(CREATE_QUOTE_V2_URL)
                .bodyValue(quoteRequest)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(QuoteResponse.class)
                .onErrorMap(QuoteClientException::new)
                .blockOptional()
                .orElse(null)
        );
  }

  @Override
  public QuoteResponse newQuoteForConversion(SiteCurrency sourceCurrency,
      SiteCurrency targetCurrency, BigDecimal sourceAmount, Long profileId,
      Long userId, QuoteType type, ConfigurationOverrides quoteConfigurationOverrides) {

    var requestBuilder = ConversionQuoteRequest.builder()
        .profile(profileId)
        .user(userId)
        .sourceCurrency(sourceCurrency.getAlpha3Code())
        .targetCurrency(targetCurrency.getAlpha3Code())
        .sourceAmount(sourceAmount)
        .type(type != null ? type : QuoteType.SPOT)
        .amountLimits(quoteConfigurationOverrides.isHasAmountLimits());

    var quoteRequest = requestBuilder.build();
    log.info("QuoteRequest for conversion: {}", quoteRequest);

    return serviceCallManager.createServiceCall()
        .timeout(TIMEOUT)
        .endpointName("QuoteClient.newQuote")
        .asIdempotent(false)
        .toContext()
        .execute(
            () -> webClient.post().uri(CREATE_QUOTE_V2_URL)
                .bodyValue(quoteRequest)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(QuoteResponse.class)
                .onErrorMap(QuoteClientException::new)
                .blockOptional()
                .orElse(null)
        );
    }
}
