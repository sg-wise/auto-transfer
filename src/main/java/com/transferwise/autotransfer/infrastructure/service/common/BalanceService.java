package com.transferwise.autotransfer.infrastructure.service.common;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BalanceService {

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final RateService rateService;

    public List<BalanceValue> getAllBalances(Long profileId) {
        BalancesQuery query = BalancesQuery.builder()
            .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .build();

        return balanceClient.getProfileBalances(profileId, query);
    }

    public Optional<MoneyValue> getTotalCashBalanceValue(Long profileId, SiteCurrency cumulativeCurrency) {
        return getTotalBalanceValue(profileId, cumulativeCurrency, true);
    }

    public Optional<MoneyValue> getTotalCashBalanceValue(SiteCurrency cumulativeCurrency, List<BalanceValue> balances) {
        return getTotalBalanceValue(cumulativeCurrency, balances, true);
    }

    public Optional<MoneyValue> getTotalBalanceValue(Long profileId, SiteCurrency cumulativeCurrency) {
        return getTotalBalanceValue(profileId, cumulativeCurrency, false);
    }

    private Optional<MoneyValue> getTotalBalanceValue(Long profileId, SiteCurrency cumulativeCurrency, boolean cashOnly) {
        BalancesQuery query = BalancesQuery.builder()
            .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .build();

        var balanceResponse = balanceClient.getProfileBalances(profileId, query);

        return getTotalBalanceValue(cumulativeCurrency, balanceResponse, cashOnly);
    }

    private Optional<MoneyValue> getTotalBalanceValue(SiteCurrency cumulativeCurrency, List<BalanceValue> balanceResponse, boolean cashOnly) {
        if (balanceResponse.isEmpty()) {
            return Optional.empty();
        }

        var balanceStream = balanceResponse.stream();

        if (cashOnly) {
            balanceStream = balanceStream.filter(balance ->
                InvestmentStateValue.NOT_INVESTED.name().equals(balance.getInvestmentState()));
        }

        var balanceList = balanceStream
            .map(balance -> new MoneyValue(balance.getAmount().getValue(), balance.getAmount().getCurrency()))
            .toList();

        return calculateBalance(balanceList, cumulativeCurrency);
    }

    private Optional<MoneyValue> calculateBalance(List<MoneyValue> balanceList, SiteCurrency cumulativeCurrency) {
        BigDecimal totalBalance = balanceList
            .stream()
            .map(moneyValue -> moneyValue.getValue().multiply(rateService.getRate(moneyValue.getCurrency(), cumulativeCurrency)))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        return Optional.of(new MoneyValue(totalBalance, cumulativeCurrency));
    }

    public Optional<BalanceToReserve> getBalanceToReserveForExcessMoney(Long profileId, MoneyValue excessAmount) {
        List<BalanceValue> balanceResponse = getAllBalances(profileId);

        var notInvestedBalances = balanceResponse.stream()
            .filter(balance -> InvestmentStateValue.NOT_INVESTED.name().equals(balance.getInvestmentState()))
            .toList();

        // First, check if there's a balance matching the currency with enough funds
        Optional<BalanceValue> matchingCurrencyBalance = notInvestedBalances.stream()
            .filter(balance -> excessAmount.getCurrency().equals(balance.getCurrency()))
            .filter(balance -> balance.getAmount().getValue().compareTo(excessAmount.getValue()) >= 0)
            .findAny();

        if (matchingCurrencyBalance.isPresent()) {
            return Optional.of(new BalanceToReserve(matchingCurrencyBalance.get(), excessAmount, false));
        }

        // Otherwise, find the balance with the highest value (converted to excess amount currency)
        Optional<BalanceValue> highestBalance = notInvestedBalances.stream()
            .max((b1, b2) -> {
                BigDecimal b1InReferenceCurrency = b1.getAmount().getValue().multiply(rateService.getRate(b1.getCurrency(), excessAmount.getCurrency()));
                BigDecimal b2InReferenceCurrency = b2.getAmount().getValue().multiply(rateService.getRate(b2.getCurrency(), excessAmount.getCurrency()));
                return b1InReferenceCurrency.compareTo(b2InReferenceCurrency);
            });

        if (highestBalance.isEmpty()) {
            return Optional.empty();
        }

        BalanceValue balance = highestBalance.get();
        BigDecimal balanceInExcessCurrency = balance.getAmount().getValue()
            .multiply(rateService.getRate(balance.getCurrency(), excessAmount.getCurrency()));

        // Determine the amount to reserve: min(balance, excessAmount)
        MoneyValue amountToReserve;
        boolean isBalanceInsufficient;
        if (balanceInExcessCurrency.compareTo(excessAmount.getValue()) >= 0) {
            // Balance is enough, reserve the full excess amount converted to balance currency
            BigDecimal amountInBalanceCurrency = excessAmount.getValue()
                .multiply(rateService.getRate(excessAmount.getCurrency(), balance.getCurrency()));
            amountToReserve = new MoneyValue(amountInBalanceCurrency, balance.getCurrency());
            isBalanceInsufficient = false;
        } else {
            // Balance is not enough, reserve all available balance
            amountToReserve = balance.getAmount();
            isBalanceInsufficient = true;
        }

        return Optional.of(new BalanceToReserve(balance, amountToReserve, isBalanceInsufficient));
    }

    public record BalanceToReserve(BalanceValue balanceValue, MoneyValue amountToReserve, boolean isBalanceInsufficient) {
    }
}
