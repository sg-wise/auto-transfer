package com.transferwise.autotransfer.infrastructure.service.grouplimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.notification.INotificationServiceClient;
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.common.RateService;
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.command.MovementCommand;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Component
@Slf4j
@AllArgsConstructor
public class MoveGroupExcessFunds {

    private GetGroupLimit getGroupLimit;
    @Qualifier("non-cached")
    private BalanceClient balanceClient;
    private final RateService rateService;
    private final ProfileService profileService;
    private final NotificationHandlerService notificationHandlerService;
    private final INotificationServiceClient notificationServiceClient;

    public void execute(Long profileId, Long balanceId, Long groupId) {
        Optional<MoneyHeldGroupLimit> maybeGroupLimit = getGroupLimit.execute(profileId, balanceId, groupId);
        if (maybeGroupLimit.isEmpty()) {
            log.info("No group limit found for profileId: {} and balanceId: {}", profileId, balanceId);
            return;
        }
        MoneyHeldGroupLimit groupLimit = maybeGroupLimit.get();
        // Get Excess Funds
        SiteCurrency limitCurrency = groupLimit.groupLimit().currency();
        Optional<BigDecimal> excessGroupFunds = calculateExcessFundsInLimitCurrency(groupLimit);
        // Move Excess Funds
        if (excessGroupFunds.isPresent()) {
            SiteCurrency currency = getCurrency(profileId, balanceId);
            BigDecimal value = getExcessFundsInBalanceCurrency(excessGroupFunds.get(), limitCurrency, currency);
            moveExcessFunds(profileId, balanceId, currency, value);
            sendNotification(profileId, value, currency, groupLimit.groupLimit().amount(), groupLimit.groupLimit().currency());
        }
    }

    private Optional<BigDecimal> calculateExcessFundsInLimitCurrency(MoneyHeldGroupLimit groupLimit) {
        BigDecimal potentialExcessFunds = groupLimit.moneyHeldInLimitCurrency().subtract(groupLimit.groupLimit().amount());
        if (BigDecimal.ZERO.compareTo(potentialExcessFunds) < 0) {
            return Optional.of(potentialExcessFunds);
        } else {
            return Optional.empty();
        }
    }

    private void moveExcessFunds(Long profileId, Long balanceId, SiteCurrency currency, BigDecimal amount) {
        log.info("[MoveGroupExcessFunds] Moving excess funds: {} {} for profileId: {} and balanceId: {}", amount, currency, profileId, balanceId);
        MovementCommand command = MovementCommand.builder()
            .amount(new MoneyValue(amount, currency))
            .sourceBalanceId(balanceId)
            .build();
        try {
            balanceClient.moneyMovementForProfile(profileId, UUID.randomUUID(), command);
        } catch (Exception e) {
            throw new RuntimeException("Failed to move excess funds for profileId " + profileId
                + " and balanceId " + balanceId, e);
        }
    }

    private void sendNotification(Long profileId, BigDecimal excessAmount, SiteCurrency excessAmountCurrency,  BigDecimal limitAmount, SiteCurrency limitAmountCurrency) {
        Long userId = profileService.getProfileById(profileId).getUserId();
        notificationServiceClient.sendNotification(notificationHandlerService.buildNotificationCommandForMoveGroupExcessFunds(profileId, userId, excessAmount, excessAmountCurrency, limitAmount, limitAmountCurrency));
    }

    private BigDecimal getExcessFundsInBalanceCurrency(BigDecimal excessFundsInLimitCurrency, SiteCurrency limitCurrency, SiteCurrency balanceCurrency) {
        if (limitCurrency.equals(balanceCurrency)) {
            return excessFundsInLimitCurrency;
        } else {
            return excessFundsInLimitCurrency.multiply(rateService.getRate(limitCurrency, balanceCurrency));
        }
    }

    private SiteCurrency getCurrency(Long profileId, Long balanceId) {
        return balanceClient.getBalance(profileId, balanceId)
            .map(balanceValue -> SiteCurrency.findByAlpha3Code(balanceValue.getCurrency().getAlpha3Code()))
            .orElseThrow(() -> new IllegalArgumentException("Balance not found for profileId " + profileId + " and balanceId " + balanceId));
    }
}
