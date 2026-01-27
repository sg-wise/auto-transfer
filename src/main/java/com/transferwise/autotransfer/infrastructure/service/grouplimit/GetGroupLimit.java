package com.transferwise.autotransfer.infrastructure.service.grouplimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.infrastructure.service.common.RateService;
import com.transferwise.autotransfer.model.grouplimit.GroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit;
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccount;
import com.transferwise.balance.presentation.api.models.MultiCurrencyAccountsResponse;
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
import java.util.Objects;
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

    public boolean hasGroupExcessFunds(Long profileId, Long balanceId, Long groupId) {
        Optional<MoneyHeldGroupLimit> maybeGroupLimit = execute(profileId, balanceId, groupId);

        if (maybeGroupLimit.isEmpty()) {
            return false;
        }

        MoneyHeldGroupLimit groupLimit = maybeGroupLimit.get();
        return groupLimit.moneyHeldInLimitCurrency().compareTo(groupLimit.groupLimit().amount()) > 0;
    }

    public boolean hasGroupExcessFunds(Long profileId) {
        List<MoneyHeldGroupLimit> groupLimits = execute(profileId);
        return groupLimits.stream()
            .anyMatch(groupLimit -> groupLimit.moneyHeldInLimitCurrency().compareTo(groupLimit.groupLimit().amount()) > 0);
    }

    public List<MoneyHeldGroupLimit> execute(Long profileId) {
        Profile profile = profileService.getProfileById(profileId);
        Country profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code()).orElse(null);
        List<GroupLimit> potentialGroupLimits = GROUP_LIMIT_CONFIG.getOrDefault(profileCountry, List.of());
        List<String> groupTypes = potentialGroupLimits.stream().map(GroupLimit::groupType).toList();

        if (potentialGroupLimits.isEmpty()) {
            return List.of();
        }

        Optional<MultiCurrencyAccountsResponse> maybeAllMca = balanceClient.getMultiCurrencyAccounts(profileId);
        if (maybeAllMca.isEmpty()) {
            log.info("[GetGroupLimit] No MultiCurrencyAccounts found for profileId: {}", profileId);
            return List.of();
        }

        List<MultiCurrencyAccount> relevantMca = maybeAllMca.get().getMultiCurrencyAccounts().stream()
            .filter(account -> groupTypes.contains(account.getType().value()))
            .toList();

        if (relevantMca.isEmpty()) {
            log.info("[GetGroupLimit] No MultiCurrencyAccount found for profileId: {} with group types: {}", profileId, groupTypes);
            return List.of();
        }

        return relevantMca.stream()
            .map(mca -> {
                Optional<GroupLimit> maybeGroupLimit = getApplicableGroupLimit(potentialGroupLimits, mca);
                return maybeGroupLimit.map(groupLimit -> new MoneyHeldGroupLimit(
                    groupLimit,
                    getTotalGroupBalanceInLimitCurrency(mca.getTotalWorth(), groupLimit.currency()),
                    mca.getId()
                )).orElse(null);
            })
            .filter(Objects::nonNull)
            .toList();

    }

    public Optional<MoneyHeldGroupLimit> execute(Long profileId, Long balanceId, Long groupId) {
        Profile profile = profileService.getProfileById(profileId);
        Country profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code()).orElse(null);
        List<GroupLimit> potentialGroupLimits = GROUP_LIMIT_CONFIG.getOrDefault(profileCountry, List.of());

        if (potentialGroupLimits.isEmpty()) {
            log.info("[GetGroupLimit] No group limit configuration for profileId: {} and country: {}", profileId, profileCountry);
            return Optional.empty();
        }

        if (groupId != null) {
            return getGroupLimitForGroupId(profile, groupId, potentialGroupLimits);
        } else {
            return getGroupLimitForBalanceId(profile, balanceId, potentialGroupLimits);
        }
    }

    public Optional<MoneyHeldGroupLimit> execute(Long profileId, Long balanceId) {
        return execute(profileId, balanceId, null);
    }

    private Optional<MoneyHeldGroupLimit> getGroupLimitForBalanceId(Profile profile, Long balanceId, List<GroupLimit> groupLimits) {
        Optional<BalanceValue> maybeBalance = balanceClient.getBalance(profile.getId(), balanceId);

        if (maybeBalance.isEmpty() || maybeBalance.get().getGroupId() == null) {
            log.info("[GetGroupLimit] Balance with groupId not found for profileId: {} and balanceId: {}", profile.getId(), balanceId);
            return Optional.empty();
        }

        return getGroupLimitForGroupId(profile, maybeBalance.get().getGroupId(), groupLimits);
    }

    private Optional<MoneyHeldGroupLimit> getGroupLimitForGroupId(Profile profile, Long groupId, List<GroupLimit> groupLimits) {
        Optional<MultiCurrencyAccount> maybeMca = balanceClient.getMultiCurrencyAccountById(profile.getId(), groupId);

        if (maybeMca.isEmpty()) {
            log.info("[GetGroupLimit] MultiCurrencyAccount not found for profileId: {} and groupId: {}", profile.getId(), groupId);
            return Optional.empty();
        }

        Optional<GroupLimit> maybeGroupLimit = getApplicableGroupLimit(groupLimits, maybeMca.get());

        if (maybeGroupLimit.isEmpty()) {
            log.info("[GetGroupLimit] No applicable group limit found for profileId: {} and groupType: {}", profile.getId(), maybeMca.get().getType().value());
            return Optional.empty();
        }

        return Optional.of(new MoneyHeldGroupLimit(
            maybeGroupLimit.get(),
            getTotalGroupBalanceInLimitCurrency(maybeMca.get().getTotalWorth(), maybeGroupLimit.get().currency()),
            groupId
        ));
    }

    private Optional<GroupLimit> getApplicableGroupLimit(List<GroupLimit> potentialGroupLimit, MultiCurrencyAccount mca) {
        return potentialGroupLimit.stream()
            .filter(limit -> limit.groupType().equals(mca.getType().value()))
            .findFirst();
    }

    private BigDecimal getTotalGroupBalanceInLimitCurrency(MoneyValue totalGroupBalance, SiteCurrency limitCurrency) {
        return totalGroupBalance.getValue().multiply(
            rateService.getRate(totalGroupBalance.getCurrency(), limitCurrency)
        );
    }

}
