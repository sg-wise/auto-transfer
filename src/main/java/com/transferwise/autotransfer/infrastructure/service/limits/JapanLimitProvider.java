package com.transferwise.autotransfer.infrastructure.service.limits;

import com.transferwise.autotransfer.client.mmruleexecutor.InternalMmRuleExecutorClient;
import com.transferwise.autotransfer.model.Money;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.mmruleexecutor.limits.interfaces.model.LimitKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;

@Slf4j
@Component
public class JapanLimitProvider implements LimitProvider {
    public static final BigDecimal DEFAULT_JPY_HOLDING_LIMIT = BigDecimal.valueOf(1_000_000);
    private static final BigDecimal TARGET_BALANCE_PERCENTAGE = BigDecimal.valueOf(0.99);

    private final InternalMmRuleExecutorClient internalMmRuleExecutorClient;

    public JapanLimitProvider(InternalMmRuleExecutorClient internalMmRuleExecutorClient) {
        this.internalMmRuleExecutorClient = internalMmRuleExecutorClient;
    }

    @Override
    public SiteCurrency getLimitCurrency() {
        return SiteCurrency.JPY;
    }

    @Override
    public BigDecimal getLimitAmount(Profile profile) {
        Optional<Money> maybeLimitAmount = Optional.ofNullable(internalMmRuleExecutorClient.getProfileLimit(profile.getId(), LimitKey.HOLD_JPY_LIMITS.name()));
        log.info("[JapanLimitProvider] Successfully obtain limit amount: {} limit amount: {}", maybeLimitAmount.isPresent(), maybeLimitAmount.map(Money::amount).orElse(DEFAULT_JPY_HOLDING_LIMIT));
        return maybeLimitAmount.map(Money::amount).orElse(DEFAULT_JPY_HOLDING_LIMIT);
    }

    @Override
    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        BigDecimal limitAmount = getLimitAmount(profile);
        return limitAmount.multiply(TARGET_BALANCE_PERCENTAGE); // 1% buffer for subsequent market movements
    }
}
