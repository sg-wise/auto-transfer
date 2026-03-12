package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand.ReleaseReason.ADDRESS_CHANGE
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT

class HoldLimitReservationReleaseSpec extends Specification {

    private HoldLimitReservationRelease holdLimitReservationRelease
    private HoldLimitBreachService holdLimitBreachService = Mock()
    private HoldLimitBreachRecordService holdLimitBreachRecordService = Mock()
    private BalanceBackofficeClient balanceBackofficeClient = Mock()
    private BalanceClient balanceClient = Mock()
    private GetExcessMoney getExcessMoney = Mock()

    def setup() {
        holdLimitReservationRelease = new HoldLimitReservationRelease(
            holdLimitBreachService,
            holdLimitBreachRecordService,
            balanceBackofficeClient,
            balanceClient,
            getExcessMoney
        )
    }

    @Unroll
    def "should release all tasks when ADDRESS_CHANGE - #scenario"() {
        given:
            def profileId = 123L
            def command = new HoldLimitReservationReleaseCommand(profileId, ADDRESS_CHANGE)

        when:
            holdLimitReservationRelease.execute(command)
        then:
            1 * holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId) >> tasks
            numberOfTasks * balanceBackofficeClient.releaseReservation(profileId, _)
            numberOfTasks * holdLimitBreachService.closeHoldLimitBreachTask(_, HoldLimitBreachClosingReason.RESERVATION_RELEASED)
        where:
            scenario      | tasks                                                                                                                                                                                                                                                     | numberOfTasks
            "no tasks"    | []                                                                                                                                                                                                                                                        | 0
            "single task" | [HoldLimitBreach.builder().id(1L).balanceReservationId(456L).profileId(123L).build()]                                                                                                                                                                       | 1
            "three tasks" | [HoldLimitBreach.builder().id(1L).balanceReservationId(456L).profileId(123L).build(), HoldLimitBreach.builder().id(2L).balanceReservationId(789L).profileId(123L).build(), HoldLimitBreach.builder().id(3L).balanceReservationId(999L).profileId(123L).build()] | 3
    }

    def "should release no tasks when BELOW_HOLD_LIMIT and no open tasks"() {
        given:
            def profileId = 123L
            def command = new HoldLimitReservationReleaseCommand(profileId, BELOW_HOLD_LIMIT)
        when:
            holdLimitReservationRelease.execute(command)
        then:
            1 * holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId) >> []
            0 * balanceClient.getBalanceReservation(_ as Long)
            0 * getExcessMoney.willAmountBreachLimit(profileId, _)
            0 * balanceBackofficeClient.releaseReservation(profileId, _)
            0 * holdLimitBreachService.closeHoldLimitBreachTask(_, HoldLimitBreachClosingReason.RESERVATION_RELEASED)
    }

    @Unroll
    def "should release #numberOfReleased task when BELOW_HOLD_LIMIT and there is one open task if causesBreach #willBreach"() {
        given:
            def profileId = 123L
            def command = new HoldLimitReservationReleaseCommand(profileId, BELOW_HOLD_LIMIT)
            def holdLimitBreach = HoldLimitBreach.builder().id(1L).balanceReservationId(456L).profileId(123L).build()
        when:
            holdLimitReservationRelease.execute(command)
        then:
            1 * holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId) >> [holdLimitBreach]
            1 * balanceClient.getBalanceReservation(holdLimitBreach.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, holdLimitBreach.getBalanceReservationId())
            1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreach
            if (willBreach) {
                0 * balanceBackofficeClient.releaseReservation(profileId, _)
                0 * holdLimitBreachService.closeHoldLimitBreachTask(_, HoldLimitBreachClosingReason.RESERVATION_RELEASED)
            } else {
                1 * balanceBackofficeClient.releaseReservation(profileId, _)
                1 * holdLimitBreachService.closeHoldLimitBreachTask(_, HoldLimitBreachClosingReason.RESERVATION_RELEASED)
            }
        where:
            willBreach | numberOfReleased
            true       | 0
            false      | 1
    }

    @Unroll
    def "should release correct amount of tasks when BELOW_HOLD_LIMIT and there are multiple open tasks - #scenario"() {
        given:
            def profileId = 123L
            def command = new HoldLimitReservationReleaseCommand(profileId, BELOW_HOLD_LIMIT)
            def HoldLimitBreach1 = HoldLimitBreach.builder().id(1L).balanceReservationId(456L).profileId(123L).build()
            def HoldLimitBreach2 = HoldLimitBreach.builder().id(2L).balanceReservationId(457L).profileId(123L).build()
            def HoldLimitBreach3 = HoldLimitBreach.builder().id(3L).balanceReservationId(458L).profileId(123L).build()
            def tasks = [HoldLimitBreach1, HoldLimitBreach2, HoldLimitBreach3]
        when:
            holdLimitReservationRelease.execute(command)
        then:
            1 * holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId) >> tasks
            1 * balanceClient.getBalanceReservation(HoldLimitBreach1.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, HoldLimitBreach1.getBalanceReservationId())
            1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreachWithTask1

            if (!willBreachWithTask1) {
                1 * balanceClient.getBalanceReservation(HoldLimitBreach2.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, HoldLimitBreach2.getBalanceReservationId())
                1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD), new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreachWithTask2
            } else {
                0 * balanceClient.getBalanceReservation(HoldLimitBreach2.getBalanceReservationId())
                0 * getExcessMoney.willAmountBreachLimit(profileId, _)
            }

            if (!willBreachWithTask2) {
                1 * balanceClient.getBalanceReservation(HoldLimitBreach3.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, HoldLimitBreach3.getBalanceReservationId())
                1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD), new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD), new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreachWithTask3
            } else {
                0 * balanceClient.getBalanceReservation(HoldLimitBreach3.getBalanceReservationId())
                0 * getExcessMoney.willAmountBreachLimit(profileId, _)
            }

            numberOfReleases * balanceBackofficeClient.releaseReservation(profileId, _)
            numberOfReleases * holdLimitBreachService.closeHoldLimitBreachTask(_, HoldLimitBreachClosingReason.RESERVATION_RELEASED)
        where:
            scenario                      | willBreachWithTask1 | willBreachWithTask2 | willBreachWithTask3 | numberOfReleases
            "will breach on task 1"       | true                | _                   | _                   | 0
            "will breach on task 2"       | false               | true                | _                   | 1
            "will breach on task 3"       | false               | false               | true                | 2
            "will not breach on any task" | false               | false               | false               | 3
    }
}
