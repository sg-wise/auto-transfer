package com.transferwise.autotransfer.infrastructure.service.limits;

import com.transferwise.autotransfer.client.mmruleexecutor.InternalMmRuleExecutorClient;
import com.transferwise.autotransfer.model.Money;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.t4b.partnersmanagement.client.core.PartnersManagementConfigStore;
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
    // 150M JPY FSA licence ceiling — applies when the Partner Hub override-jpy-limit property is true
    static final BigDecimal JPY_HOLDING_LIMIT_CEILING = BigDecimal.valueOf(150_000_000);

    private static final String OVERRIDE_JPY_LIMIT = "override-jpy-limit";
    private static final String TPP_PROFILE_IDS = "3pp-profile-ids";

    private final InternalMmRuleExecutorClient internalMmRuleExecutorClient;
    private final PartnersManagementConfigStore configStore;

    public JapanLimitProvider(
        InternalMmRuleExecutorClient internalMmRuleExecutorClient,
        PartnersManagementConfigStore configStore
    ) {
        this.internalMmRuleExecutorClient = internalMmRuleExecutorClient;
        this.configStore = configStore;
    }

    @Override
    public SiteCurrency getLimitCurrency() {
        return SiteCurrency.JPY;
    }

    @Override
    public BigDecimal getLimitAmount(Profile profile) {
        if (isJpyLimitOverrideEnabled(profile)) {
            log.info("[JapanLimitProvider] Profile {} has JPY limit override enabled via Partner Hub, applying 150M JPY holding limit",
                profile.getId());
            return JPY_HOLDING_LIMIT_CEILING;
        }

        Optional<Money> maybeLimitAmount = Optional.ofNullable(internalMmRuleExecutorClient.getProfileLimit(profile.getId(), LimitKey.HOLD_JPY_LIMITS.name()));
        log.info("[JapanLimitProvider] Successfully obtain limit amount: {} limit amount: {}", maybeLimitAmount.isPresent(), maybeLimitAmount.map(Money::amount).orElse(DEFAULT_JPY_HOLDING_LIMIT));
        return maybeLimitAmount.map(Money::amount).orElse(DEFAULT_JPY_HOLDING_LIMIT);
    }

    private boolean isJpyLimitOverrideEnabled(Profile profile) {
        String profileIdStr = String.valueOf(profile.getId());
        return configStore.getPartnersByConfigKeyAndValue(OVERRIDE_JPY_LIMIT, Boolean.TRUE.toString())
            .stream()
            .anyMatch(partner -> partner.getConfigItems().stream()
                .filter(item -> TPP_PROFILE_IDS.equals(item.getKey()))
                .flatMap(item -> item.getValues().stream())
                .anyMatch(profileIdStr::equals));
    }

    @Override
    public BigDecimal getTargetBalanceAmountAfterExcessRefund(Profile profile) {
        BigDecimal limitAmount = getLimitAmount(profile);
        BigDecimal targetAmount = limitAmount.multiply(TARGET_BALANCE_PERCENTAGE);
        log.info("[JapanLimitProvider] Profile {} defund target: {} JPY (limit={} JPY)", profile.getId(), targetAmount, limitAmount);
        return targetAmount;
    }
}
