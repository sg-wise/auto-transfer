package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionCommand;
import com.transferwise.autotransfer.holdlimit.model.HoldLimitAutoConversionResult;
import com.wise.balance.interfaces.command.MovementCommand;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AutoConversion {

    private static final String LOG_PREFIX = "[HoldLimitAutoConversion]";
    private static final String MOVEMENT_CHANNEL_NAME = "TRANSFER";

    @Qualifier("cached")
    private final BalanceClient balanceClient;
    private final QuoteClient quoteClient;

    public HoldLimitAutoConversionResult execute(HoldLimitAutoConversionCommand command, UUID idempotencyUUID) {
        Long profileId = command.profileId();
        log.info("{} Processing auto-conversion for profileId={}, sourceBalanceId={}, amount={} {} to {}",
            LOG_PREFIX, profileId, command.sourceBalanceId(), command.amount(), command.currency(), command.targetCurrency());

        QuoteClient.QuoteResponse quote = quoteClient.newQuoteForConversion(
            command.currency(),
            command.targetCurrency(),
            command.amount(),
            profileId,
            command.userId(),
            QuoteClient.QuoteType.SPOT,
            QuoteClient.ConfigurationOverrides.builder().hasAmountLimits(false).build());

        MovementCommand movementCommand = MovementCommand.builder()
            .quoteId(quote.getId())
            .sourceBalanceId(command.sourceBalanceId())
            .build();
        if (StringUtils.isNotBlank(command.transferId())) {
            movementCommand.setChannelName(MOVEMENT_CHANNEL_NAME);
            movementCommand.setChannelReferenceId(command.transferId());
        }

        var result = balanceClient.moneyMovementForProfile(profileId, idempotencyUUID, movementCommand);
        log.info("{} Successfully converted {} {} to {} for profileId={}, quoteId={}, conversionId={}",
            LOG_PREFIX, command.amount(), command.currency(), command.targetCurrency(), profileId, quote.getId(), result.getId());
        return new HoldLimitAutoConversionResult(quote.getId(), result.getId());
    }
}
