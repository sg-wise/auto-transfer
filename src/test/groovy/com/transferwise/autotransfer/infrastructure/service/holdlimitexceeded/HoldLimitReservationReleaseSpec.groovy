package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient
import com.transferwise.autotransfer.factory.BalanceTestFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand.ReleaseReason.ADDRESS_CHANGE
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT

class HoldLimitReservationReleaseSpec extends Specification {

    private HoldLimitReservationRelease holdLimitReservationRelease
    private LaunchpadTaskService launchpadTaskService = Mock()
    private LaunchpadTaskRecordService launchpadTaskRecordService = Mock()
    private BalanceBackofficeClient balanceBackofficeClient = Mock()
    private BalanceClient balanceClient = Mock()
    private GetExcessMoney getExcessMoney = Mock()

    def setup() {
        holdLimitReservationRelease = new HoldLimitReservationRelease(
            launchpadTaskService,
            launchpadTaskRecordService,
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
            1 * launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId) >> tasks
            numberOfTasks * balanceBackofficeClient.releaseReservation(profileId, _)
            numberOfTasks * launchpadTaskService.closeLaunchpadTask(_, LaunchpadTaskClosingReason.RESERVATION_RELEASED)
        where:
            scenario      | tasks                                                                                                                                                                                                                                                     | numberOfTasks
            "no tasks"    | []                                                                                                                                                                                                                                                        | 0
            "single task" | [LaunchpadTask.builder().id(1L).balanceReservationId(456L).profileId(123L).build()]                                                                                                                                                                       | 1
            "three tasks" | [LaunchpadTask.builder().id(1L).balanceReservationId(456L).profileId(123L).build(), LaunchpadTask.builder().id(2L).balanceReservationId(789L).profileId(123L).build(), LaunchpadTask.builder().id(3L).balanceReservationId(999L).profileId(123L).build()] | 3
    }

    def "should release no tasks when BELOW_HOLD_LIMIT and no open tasks"() {
        given:
            def profileId = 123L
            def command = new HoldLimitReservationReleaseCommand(profileId, BELOW_HOLD_LIMIT)
        when:
            holdLimitReservationRelease.execute(command)
        then:
            1 * launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId) >> []
            0 * balanceClient.getBalanceReservation(_ as Long)
            0 * getExcessMoney.willAmountBreachLimit(profileId, _)
            0 * balanceBackofficeClient.releaseReservation(profileId, _)
            0 * launchpadTaskService.closeLaunchpadTask(_, LaunchpadTaskClosingReason.RESERVATION_RELEASED)
    }

    @Unroll
    def "should release #numberOfReleased task when BELOW_HOLD_LIMIT and there is one open task if causesBreach #willBreach"() {
        given:
            def profileId = 123L
            def command = new HoldLimitReservationReleaseCommand(profileId, BELOW_HOLD_LIMIT)
            def launchpadTask = LaunchpadTask.builder().id(1L).balanceReservationId(456L).profileId(123L).build()
        when:
            holdLimitReservationRelease.execute(command)
        then:
            1 * launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId) >> [launchpadTask]
            1 * balanceClient.getBalanceReservation(launchpadTask.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, launchpadTask.getBalanceReservationId())
            1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreach
            if (willBreach) {
                0 * balanceBackofficeClient.releaseReservation(profileId, _)
                0 * launchpadTaskService.closeLaunchpadTask(_, LaunchpadTaskClosingReason.RESERVATION_RELEASED)
            } else {
                1 * balanceBackofficeClient.releaseReservation(profileId, _)
                1 * launchpadTaskService.closeLaunchpadTask(_, LaunchpadTaskClosingReason.RESERVATION_RELEASED)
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
            def launchpadTask1 = LaunchpadTask.builder().id(1L).balanceReservationId(456L).profileId(123L).build()
            def launchpadTask2 = LaunchpadTask.builder().id(2L).balanceReservationId(457L).profileId(123L).build()
            def launchpadTask3 = LaunchpadTask.builder().id(3L).balanceReservationId(458L).profileId(123L).build()
            def tasks = [launchpadTask1, launchpadTask2, launchpadTask3]
        when:
            holdLimitReservationRelease.execute(command)
        then:
            1 * launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId) >> tasks
            1 * balanceClient.getBalanceReservation(launchpadTask1.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, launchpadTask1.getBalanceReservationId())
            1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreachWithTask1

            if (!willBreachWithTask1) {
                1 * balanceClient.getBalanceReservation(launchpadTask2.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, launchpadTask2.getBalanceReservationId())
                1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD), new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreachWithTask2
            } else {
                0 * balanceClient.getBalanceReservation(launchpadTask2.getBalanceReservationId())
                0 * getExcessMoney.willAmountBreachLimit(profileId, _)
            }

            if (!willBreachWithTask2) {
                1 * balanceClient.getBalanceReservation(launchpadTask3.getBalanceReservationId()) >> BalanceTestFactory.aWithdrawalResponse(BigDecimal.valueOf(100), SiteCurrency.USD, launchpadTask3.getBalanceReservationId())
                1 * getExcessMoney.willAmountBreachLimit(profileId, List.of(new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD), new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD), new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.USD))) >> willBreachWithTask3
            } else {
                0 * balanceClient.getBalanceReservation(launchpadTask3.getBalanceReservationId())
                0 * getExcessMoney.willAmountBreachLimit(profileId, _)
            }

            numberOfReleases * balanceBackofficeClient.releaseReservation(profileId, _)
            numberOfReleases * launchpadTaskService.closeLaunchpadTask(_, LaunchpadTaskClosingReason.RESERVATION_RELEASED)
        where:
            scenario                      | willBreachWithTask1 | willBreachWithTask2 | willBreachWithTask3 | numberOfReleases
            "will breach on task 1"       | true                | _                   | _                   | 0
            "will breach on task 2"       | false               | true                | _                   | 1
            "will breach on task 3"       | false               | false               | true                | 2
            "will not breach on any task" | false               | false               | false               | 3
    }
}
