package com.transferwise.autotransfer.infrastructure.service.common

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import spock.lang.Specification

class BalanceServiceTest extends Specification {

    BalanceService balanceService
    BalanceClient balanceClient = Mock()
    RateService rateService = Mock()

    def setup() {
        balanceService = new BalanceService(balanceClient, rateService)
    }

    def "getBalanceToReserveForExcessMoney returns matching currency balance with sufficient funds"() {
        given:
            Long profileId = 123L
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD)

            BalanceValue sgdBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(1500),
                SiteCurrency.SGD,
                1L,
                10L,
                true,
                true,
                false
            )

            BalanceValue usdBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(2000),
                SiteCurrency.USD,
                2L,
                20L,
                true,
                true,
                false
            )

        when:
            Optional<BalanceService.BalanceToReserve> result = balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount)

        then:
            1 * balanceClient.getProfileBalances(profileId, _) >> [sgdBalance, usdBalance]
            0 * rateService.getRate(_, _)

            result.isPresent()
            result.get().balanceValue().getId() == 1L
            result.get().balanceValue().getCurrency() == SiteCurrency.SGD
            result.get().amountToReserve().getValue() == BigDecimal.valueOf(1000)
            result.get().amountToReserve().getCurrency() == SiteCurrency.SGD
            !result.get().isBalanceInsufficient()
    }

    def "getBalanceToReserveForExcessMoney returns highest balance when matching currency has insufficient funds"() {
        given:
            Long profileId = 123L
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD)

            BalanceValue sgdBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(500),
                SiteCurrency.SGD,
                1L,
                10L,
                true,
                true,
                false
            )

            BalanceValue usdBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(2000),
                SiteCurrency.USD,
                2L,
                20L,
                true,
                true,
                false
            )

        when:
            Optional<BalanceService.BalanceToReserve> result = balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount)

        then:
            1 * balanceClient.getProfileBalances(profileId, _) >> [sgdBalance, usdBalance]
            2 * rateService.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> BigDecimal.valueOf(1.35)
            1 * rateService.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> BigDecimal.ONE
            1 * rateService.getRate(SiteCurrency.SGD, SiteCurrency.USD) >> BigDecimal.valueOf(0.74)

            result.isPresent()
            result.get().balanceValue().getId() == 2L
            result.get().balanceValue().getCurrency() == SiteCurrency.USD
            result.get().amountToReserve().getCurrency() == SiteCurrency.USD
            !result.get().isBalanceInsufficient()
    }

    def "getBalanceToReserveForExcessMoney marks as insufficient when highest balance is less than excess amount"() {
        given:
            Long profileId = 123L
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD)

            BalanceValue sgdBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(300),
                SiteCurrency.SGD,
                1L,
                10L,
                true,
                true,
                false
            )

            BalanceValue usdBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(500),
                SiteCurrency.USD,
                2L,
                20L,
                true,
                true,
                false
            )

        when:
            Optional<BalanceService.BalanceToReserve> result = balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount)

        then:
            1 * balanceClient.getProfileBalances(profileId, _) >> [sgdBalance, usdBalance]
            2 * rateService.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> BigDecimal.valueOf(1.35)
            1 * rateService.getRate(SiteCurrency.SGD, SiteCurrency.SGD) >> BigDecimal.ONE

            result.isPresent()
            result.get().balanceValue().getId() == 2L
            result.get().balanceValue().getCurrency() == SiteCurrency.USD
            result.get().amountToReserve().getValue() == BigDecimal.valueOf(500)
            result.get().amountToReserve().getCurrency() == SiteCurrency.USD
            result.get().isBalanceInsufficient()
    }

    def "getBalanceToReserveForExcessMoney filters out INVESTED balances"() {
        given:
            Long profileId = 123L
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD)

            BalanceValue investedBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(5000),
                SiteCurrency.SGD,
                1L,
                10L,
                true,
                true,
                true // INVESTED
            )

            BalanceValue notInvestedBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(2000),
                SiteCurrency.USD,
                2L,
                20L,
                true,
                true,
                false // NOT_INVESTED
            )

        when:
            Optional<BalanceService.BalanceToReserve> result = balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount)

        then:
            1 * balanceClient.getProfileBalances(profileId, _) >> [investedBalance, notInvestedBalance]
            1 * rateService.getRate(SiteCurrency.USD, SiteCurrency.SGD) >> BigDecimal.valueOf(1.35)
            1 * rateService.getRate(SiteCurrency.SGD, SiteCurrency.USD) >> BigDecimal.valueOf(0.74)

            result.isPresent()
            result.get().balanceValue().getId() == 2L
            result.get().balanceValue().getCurrency() == SiteCurrency.USD
    }

    def "getBalanceToReserveForExcessMoney returns empty when no NOT_INVESTED balances exist"() {
        given:
            Long profileId = 123L
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD)

            BalanceValue investedBalance = BalanceHelper.makeBalanceValue(
                BigDecimal.valueOf(5000),
                SiteCurrency.SGD,
                1L,
                10L,
                true,
                true,
                true // INVESTED
            )

        when:
            Optional<BalanceService.BalanceToReserve> result = balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount)

        then:
            1 * balanceClient.getProfileBalances(profileId, _) >> [investedBalance]
            0 * rateService.getRate(_, _)

            result.isEmpty()
    }

    def "getBalanceToReserveForExcessMoney returns empty when no balances exist"() {
        given:
            Long profileId = 123L
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(1000), SiteCurrency.SGD)

        when:
            Optional<BalanceService.BalanceToReserve> result = balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount)

        then:
            1 * balanceClient.getProfileBalances(profileId, _) >> []
            0 * rateService.getRate(_, _)

            result.isEmpty()
    }
}
