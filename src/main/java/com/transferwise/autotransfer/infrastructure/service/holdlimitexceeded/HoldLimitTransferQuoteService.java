package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.quote.QuoteClient.ConfigurationOverrides;
import com.transferwise.autotransfer.client.quote.QuoteClient.PaymentOptionResponse;
import com.transferwise.autotransfer.client.quote.QuoteClient.QuoteResponse;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class HoldLimitTransferQuoteService {

    private static final BigDecimal MY_TARGET_AMOUNT_CAP = new BigDecimal("10000");

    private final QuoteClient quoteClient;
    private final ISystemOptionService systemOptionService;

    public QuoteResponse getQuote(BigDecimal sourceAmount, SiteCurrency sourceCurrency, SiteCurrency targetCurrency, Profile profile) {
        var overrides = ConfigurationOverrides.builder().hasAmountLimits(false).payInMethod(QuoteClient.BALANCE_PAYIN_METHOD).build();
        QuoteResponse quote = quoteClient.newQuote(sourceCurrency, targetCurrency, sourceAmount, profile, overrides);
        if (!systemOptionService.getBooleanValue(SystemOptions.ENABLE_MY_HOLD_LIMIT_TRANSFER_CAP, false)
            || profile.getAddress() == null
            || !Country.MY.countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code())
            || targetCurrency != SiteCurrency.MYR) {
            return quote;
        }

        PaymentOptionResponse balanceOption = balanceOption(quote);
        if (balanceOption.getTargetAmount().compareTo(MY_TARGET_AMOUNT_CAP) <= 0) {
            return quote;
        }

        log.info(
            "[HoldLimitTransferQuoteService] Quote {} target amount {} {} exceeds cap {} MYR for profile {}, requesting capped quote",
            quote.getId(),
            balanceOption.getTargetAmount(),
            targetCurrency,
            MY_TARGET_AMOUNT_CAP,
            profile.getId()
        );
        QuoteResponse cappedQuote = quoteClient.newQuoteWithTargetAmount(
            sourceCurrency, targetCurrency, MY_TARGET_AMOUNT_CAP, profile, null, null, overrides);
        PaymentOptionResponse cappedBalanceOption = balanceOption(cappedQuote);
        if (cappedBalanceOption.getSourceAmount().compareTo(sourceAmount) > 0) {
            throw new IllegalStateException("Capped quote source amount exceeds the balance reservation");
        }
        if (cappedBalanceOption.getTargetAmount().compareTo(MY_TARGET_AMOUNT_CAP) > 0) {
            throw new IllegalStateException("Capped quote target amount exceeds the MY hold limit transfer cap");
        }
        log.info(
            "[HoldLimitTransferQuoteService] Replacing quote {} with capped quote {} for profile {}: source {} {}, target {} {}",
            quote.getId(),
            cappedQuote.getId(),
            profile.getId(),
            cappedBalanceOption.getSourceAmount(),
            sourceCurrency,
            cappedBalanceOption.getTargetAmount(),
            targetCurrency
        );
        return cappedQuote;
    }

    private PaymentOptionResponse balanceOption(QuoteResponse quote) {
        if (quote == null || quote.getPaymentOptions() == null) {
            throw new IllegalStateException("Quote has no payment options");
        }
        return quote.getPaymentOptions().stream()
            .filter(option -> QuoteClient.BALANCE_PAYIN_METHOD.equals(option.getPayIn()))
            .filter(option -> option.getSourceAmount() != null && option.getTargetAmount() != null)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Quote has no balance payment option with amounts"));
    }
}
