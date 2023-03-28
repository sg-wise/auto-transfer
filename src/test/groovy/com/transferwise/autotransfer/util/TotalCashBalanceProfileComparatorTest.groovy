package com.transferwise.autotransfer.util

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.model.TotalCashBalanceProfile
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import java.util.stream.Collectors

class TotalCashBalanceProfileComparatorTest extends Specification {

    private TotalCashBalanceProfileComparator comparator;

    def "Comparator returns correct order of TotalCashBalanceProfiles"() {
        given:
            def input = [
                    createTotalCashBalanceProfile(10L, false, false, 1000),
                    createTotalCashBalanceProfile(20L, false, false, 2000),
                    createTotalCashBalanceProfile(30L, false, true, 1000),
                    createTotalCashBalanceProfile(40L, false, true, 2000),
                    createTotalCashBalanceProfile(50L, true, false, 1000),
                    createTotalCashBalanceProfile(60L, true, false, 2000),
                    createTotalCashBalanceProfile(70L, true, true, 1000),
                    createTotalCashBalanceProfile(80L, true, true, 2000)]

        when:
            def output = input.stream().sorted(new TotalCashBalanceProfileComparator())
                    .map(TotalCashBalanceProfile::getProfile)
                    .map(p -> p.getId())
                    .collect(Collectors.toList())

        then:
            output == [40, 30, 80, 70, 20, 10, 60, 50]
    }

    TotalCashBalanceProfile createTotalCashBalanceProfile(Long profileId, boolean isPartner, boolean hasExcessAmountAccount, long balance) {
        new TotalCashBalanceProfile(
                ProfileFactory.aProfileWithProperties([id: profileId, country: Country.SG]),
                new MoneyValue(BigDecimal.valueOf(balance), SiteCurrency.SGD),
                hasExcessAmountAccount ? new ExcessMoneyAccountModel() : null,
                isPartner
        )
    }
}
