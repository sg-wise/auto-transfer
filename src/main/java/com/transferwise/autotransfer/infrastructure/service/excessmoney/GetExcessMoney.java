package com.transferwise.autotransfer.infrastructure.service.excessmoney;

import com.google.common.base.Preconditions;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.common.RateService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
@Service
public class GetExcessMoney {

    private final ProfileService profileService;
    private final BalanceService balanceService;
    private final RateService rateService;
    private final GetExcessMoneyRefundRule getExcessMoneyRefundRule;

    public static final Set<String> CUMULATIVE_AGGREGATION_PARTNERS = Set.of("tigerbrokers-cards");

    public boolean exists(Long profileId) {
        return execute(profileId).isPresent();
    }

    public Optional<ExcessMoney> execute(Long profileId) {
        try {
            Profile profile = profileService.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return getExcessMoneyRefundRule.getApplicableRule(profile)
                .flatMap(config -> getExcessMoneyInLimitCurrency(config, profile));
        } catch (Exception ex) {
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    public Optional<ExcessMoney> execute(Long profileId, SiteCurrency depositCurrency) {
        try {
            Profile profile = profileService.getProfileById(profileId);
            Preconditions.checkNotNull(profile, "Cannot fetch profile for id=%s", profileId);
            return getExcessMoneyRefundRule.getApplicableRule(profile)
                .flatMap(config -> getExcessMoneyForDeposits(config, profile, depositCurrency));
        } catch (Exception ex) {
            // todo: Should likely move this to reliable kafka to tw-task consumer & not swallow this error here
            log.error("Failed to compute excess money for profile id={} [{}]", profileId, ex.getMessage(), ex);
            return Optional.empty();
        }
    }

    private Optional<ExcessMoney> getExcessMoneyForDeposits(ExcessMoneyRefundRule config, Profile profile, SiteCurrency depositCurrency) {
        Optional<ExcessMoney> excessMoneyInLimitCurrencyOptional = getExcessMoneyInLimitCurrency(config, profile);
        if (excessMoneyInLimitCurrencyOptional.isEmpty()) {
            return Optional.empty();
        }

        BigDecimal excessMoney = excessMoneyInLimitCurrencyOptional.get().getExcessAmount().getValue();
        BigDecimal excessMoneyInDepositCurrency = excessMoney.multiply(rateService.getRate(config.getLimitCurrency(), depositCurrency));

        return Optional.of(new ExcessMoney(config, new MoneyValue(excessMoneyInDepositCurrency, depositCurrency),
            excessMoneyInLimitCurrencyOptional.get().getExcessAmountInLimitCurrency(), profile));
    }

    private Optional<ExcessMoney> getExcessMoneyInLimitCurrency(ExcessMoneyRefundRule config, Profile profile) {
        var totalCashBalanceValueOptional = balanceService.getTotalCashBalanceValue(profile.getId(), config.getLimitCurrency());

        if (totalCashBalanceValueOptional.isEmpty()) {
            return Optional.empty();
        }

        MoneyValue totalCashBalanceValue = totalCashBalanceValueOptional.get();
        log.info("[EXCESS MONEY] Total balance for profile={} is={} {}", profile.getId(), totalCashBalanceValue.getValue(), totalCashBalanceValue.getCurrency());

        if (totalCashBalanceValue.getValue().compareTo(config.getLimitAmount(profile)) <= 0) {
            return Optional.empty();
        }

        BigDecimal excessMoney = totalCashBalanceValue.getValue().subtract(config.getTargetBalanceAmountAfterExcessRefund(profile));
        return Optional.of(new ExcessMoney(config, new MoneyValue(excessMoney, config.getLimitCurrency()), new MoneyValue(excessMoney, config.getLimitCurrency()), profile));
    }
}
