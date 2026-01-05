package com.transferwise.autotransfer.infrastructure.service.grouplimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.common.RateService;
import com.transferwise.autotransfer.model.grouplimit.GroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit;
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccount;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@Slf4j
@AllArgsConstructor
public class GetGroupLimit {

    @Qualifier("non-cached")
    private BalanceClient balanceClient;
    private ProfileService profileService;
    private RateService rateService;

    public static Map<Country, List<GroupLimit>> GROUP_LIMIT_CONFIG = Map.of(
        Country.AU, List.of(
            new GroupLimit(BigDecimal.valueOf(999), SiteCurrency.AUD, "KID")
        ),
        Country.NZ, List.of(
            new GroupLimit(BigDecimal.valueOf(999), SiteCurrency.NZD, "KID")
        ),
        Country.SG, List.of(
            new GroupLimit(BigDecimal.valueOf(1000), SiteCurrency.SGD, "KID")
        )
    );

    public Optional<MoneyHeldGroupLimit> execute(Long profileId, Long balanceId) {

        Profile profile = profileService.getProfileById(profileId);
        Country profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code()).orElse(null);

        if (noApplicableGroupLimitForCountry(profileCountry)) {
            log.warn("No group limit configuration for profileId: {} and country: {}", profileId, profileCountry);
            return Optional.empty();
        }

        Optional<BalanceValue> maybeBalance = balanceClient.getBalance(profileId, balanceId);

        if (maybeBalance.isEmpty() || maybeBalance.get().getGroupId() == null) {
            log.warn("Balance with groupId not found for profileId: {} and balanceId: {}", profileId, balanceId);
            return Optional.empty();
        }

        Optional<MultiCurrencyAccount> maybeMca = balanceClient.getMultiCurrencyAccountById(profileId, maybeBalance.get().getGroupId());

        if (maybeMca.isEmpty()) {
            log.warn("MultiCurrencyAccount not found for profileId: {} and groupId: {}", profileId, maybeBalance.get().getGroupId());
            return Optional.empty();
        }

        Optional<GroupLimit> maybeGroupLimit = getApplicableGroupLimit(profileCountry, maybeMca.get());

        if (maybeGroupLimit.isEmpty()) {
            log.warn("No applicable group limit found for profileId: {}, country: {} and groupType: {}", profileId, profileCountry, maybeMca.get().getType().value());
            return Optional.empty();
        }

        BigDecimal totalGroupBalanceInLimitCurrency = getTotalGroupBalanceInLimitCurrency(maybeMca.get().getTotalWorth(), maybeGroupLimit.get().currency());

        return Optional.of(new MoneyHeldGroupLimit(
            maybeGroupLimit.get(),
            totalGroupBalanceInLimitCurrency
        ));
    }

    private boolean noApplicableGroupLimitForCountry(Country profileCountry) {
        return !GROUP_LIMIT_CONFIG.containsKey(profileCountry);
    }

    private Optional<GroupLimit> getApplicableGroupLimit(Country profileCountry, MultiCurrencyAccount mca) {
        return GROUP_LIMIT_CONFIG.get(profileCountry).stream()
            .filter(limit -> limit.groupType().equals(mca.getType().value()))
            .findFirst();
    }

    private BigDecimal getTotalGroupBalanceInLimitCurrency(MoneyValue totalGroupBalance, SiteCurrency limitCurrency) {
        return totalGroupBalance.getValue().multiply(
            rateService.getRate(totalGroupBalance.getCurrency(), limitCurrency)
        );
    }

}
