package com.transferwise.autotransfer.infrastructure.service.thbautoconversion;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.model.ThbAutoConversionCommand;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.command.MovementCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class ThbAutoConversion {

    private static final String LOG_PREFIX = "[ThbAutoConversion]";
    private static final String MOVEMENT_CHANNEL_NAME = "TRANSFER";

    @Qualifier("cached")
    private final BalanceClient balanceClient;

    private final QuoteClient quoteClient;

    public ConversionResult execute(ThbAutoConversionCommand command, UUID idempotencyUUID) {
        final Long profileId = command.profileId();

        log.info("{} Processing THB auto-conversion for profileId={}, sourceBalanceId={}, amount={} {}",
            LOG_PREFIX, profileId, command.sourceBalanceId(), command.amount(), command.currency());

        QuoteClient.QuoteResponse quote;
        try {
            quote = quoteClient.newQuoteForConversion(
                command.currency(), SiteCurrency.THB, command.amount(), profileId, command.userId(),
                QuoteClient.QuoteType.SPOT, QuoteClient.ConfigurationOverrides.builder().hasAmountLimits(false).build());
        } catch (Exception e) {
            throw new RuntimeException("Failed to create quote for profileId=" + profileId, e);
        }

        log.info("{} Created quote {} for profileId={}, {} {} -> THB",
            LOG_PREFIX, quote.getId(), profileId, command.amount(), command.currency());

        MovementCommand movementCommand = MovementCommand.builder()
            .quoteId(quote.getId())
            .sourceBalanceId(command.sourceBalanceId())
            .build();
        movementCommand.setChannelName(MOVEMENT_CHANNEL_NAME);
        movementCommand.setChannelReferenceId(command.transferId());

        try {
            var result = balanceClient.moneyMovementForProfile(profileId, idempotencyUUID, movementCommand);
            log.info("{} Successfully converted {} {} to THB for profileId={}, quoteId={}, conversionId={}",
                LOG_PREFIX, command.amount(), command.currency(), profileId, quote.getId(), result.getId());
            return new ConversionResult(result.getId(), result.getTargetAmount().getValue(), result.getTargetAmount().getCurrency());
        } catch (Exception e) {
            throw new RuntimeException("Failed to execute money movement for profileId=" + profileId + ", quoteId=" + quote.getId(), e);
        }
    }

    public record ConversionResult(Long conversionId, BigDecimal convertedAmount, SiteCurrency convertedCurrency) {
    }
}
