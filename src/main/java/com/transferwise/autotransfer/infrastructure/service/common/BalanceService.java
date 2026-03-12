package com.transferwise.autotransfer.infrastructure.service.common;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.InvestmentStateValue;
import com.wise.balance.interfaces.vo.MoneyValue;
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

    public Optional<MoneyValue> getTotalCashBalanceValue(Long profileId, SiteCurrency cumulativeCurrency) {
        return getBalanceValue(profileId, cumulativeCurrency, true);
    }

    public Optional<MoneyValue> getTotalBalanceValue(Long profileId, SiteCurrency cumulativeCurrency) {
        return getBalanceValue(profileId, cumulativeCurrency, false);
    }

    private Optional<MoneyValue> getBalanceValue(Long profileId, SiteCurrency cumulativeCurrency, boolean cashOnly) {
        BalancesQuery query = BalancesQuery.builder()
            .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
            .build();

        var balanceResponse = balanceClient.getProfileBalances(profileId, query);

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
}
