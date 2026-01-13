package com.transferwise.autotransfer.infrastructure.service.grouplimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.infrastructure.service.common.RateService
import com.transferwise.autotransfer.model.grouplimit.GroupLimit
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.command.MovementCommand
import org.junit.jupiter.api.BeforeEach
import spock.lang.Specification
import spock.lang.Unroll

class MoveGroupExcessFundsSpec extends Specification {

    private GetGroupLimit getGroupLimit
    private BalanceClient balanceClient
    private RateService rateService
    private MoveGroupExcessFunds moveGroupExcessFunds

    @BeforeEach
    void setup() {
        getGroupLimit = Mock(GetGroupLimit)
        balanceClient = Mock(BalanceClient)
        rateService = Mock(RateService)
        moveGroupExcessFunds = new MoveGroupExcessFunds(getGroupLimit, balanceClient, rateService)
    }

    def "should not move funds when no group limit found"() {
        given:
        def profileId = 123L
        def balanceId = 456L
        def groupId = 789L

        when:
        moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
        1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.empty()
        0 * balanceClient.moneyMovementForProfile(_, _, _)
    }

    def "should not move funds when there is no excess - money held is less than limit"() {
        given:
        def profileId = 123L
        def balanceId = 456L
        def groupId = 789L
        def groupLimit = new GroupLimit(new BigDecimal("100"), SiteCurrency.GBP, "KID")
        def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, new BigDecimal("80"))

        when:
        moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
        1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
        0 * balanceClient.moneyMovementForProfile(_, _, _)
    }

    def "should not move funds when there is no excess - money held equals limit"() {
        given:
        def profileId = 123L
        def balanceId = 456L
        def groupId = 789L
        def groupLimit = new GroupLimit(new BigDecimal("100"), SiteCurrency.GBP, "KID")
        def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, new BigDecimal("100"))

        when:
        moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
        1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
        0 * balanceClient.moneyMovementForProfile(_, _, _)
    }

    def "should move excess funds when money held exceeds limit"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def limitAmount = new BigDecimal("1000")
            def moneyHeld = new BigDecimal("1500")
            def expectedExcess = new BigDecimal("300") // (1500 - 1000) * 0.6 = 500 * 0.6
            def groupLimit = new GroupLimit(limitAmount, SiteCurrency.SGD, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, moneyHeld)
            def balance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(50), SiteCurrency.GBP, balanceId, groupId)

        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
            1 * rateService.getRate(SiteCurrency.SGD, SiteCurrency.GBP) >> new BigDecimal("0.6")
            1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balance)
            1 * balanceClient.moneyMovementForProfile(profileId, _, { MovementCommand command ->
                command.amount.value == expectedExcess &&
                command.amount.currency == SiteCurrency.GBP &&
                command.sourceBalanceId == balanceId
            })
    }

    @Unroll
    def "should move excess funds when limit currency same as balance currency - #currency"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def limitAmount = new BigDecimal("1000")
            def moneyHeld = new BigDecimal("1500")
            def expectedExcess = new BigDecimal("500") // 1500 - 1000 (no conversion needed)
            def groupLimit = new GroupLimit(limitAmount, currency, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, moneyHeld)
            def balance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(50), currency, balanceId, groupId)

        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
            1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balance)
            0 * rateService.getRate(_, _) // No conversion needed when currencies match
            1 * balanceClient.moneyMovementForProfile(profileId, _, { MovementCommand command ->
                command.amount.value == expectedExcess &&
                command.amount.currency == currency &&
                command.sourceBalanceId == balanceId
            })

        where:
            currency << [SiteCurrency.SGD, SiteCurrency.AUD, SiteCurrency.NZD]
    }
}
