package com.transferwise.autotransfer.infrastructure.service.grouplimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.model.grouplimit.GroupLimit
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITaskDataSerializer
import com.transferwise.tasks.ITasksService
import spock.lang.Specification

class ProfileGroupExcessFundsSpec extends Specification {

    private GetGroupLimit getGroupLimit
    private ITaskDataSerializer taskDataSerializer
    private ITasksService tasksService
    private BalanceClient balanceClient
    private ProfileGroupExcessFunds profileGroupExcessFunds

    def setup() {
        getGroupLimit = Mock(GetGroupLimit)
        taskDataSerializer = Mock(ITaskDataSerializer)
        tasksService = Mock(ITasksService)
        balanceClient = Mock(BalanceClient)
        profileGroupExcessFunds = new ProfileGroupExcessFunds(getGroupLimit, taskDataSerializer, tasksService, balanceClient)
    }

    def "should schedule tasks when applicable limits exist"() {
        given:
            def profileId = 123L
            def groupId1 = 789L
            def groupId2 = 790L
            def balanceId1 = 101L
            def balanceId2 = 102L
            def groupLimit1 = new GroupLimit(BigDecimal.valueOf(1000), SiteCurrency.SGD, "KID")
            def groupLimit2 = new GroupLimit(BigDecimal.valueOf(999), SiteCurrency.AUD, "KID")
            def moneyHeldGroupLimit1 = new MoneyHeldGroupLimit(groupLimit1, BigDecimal.valueOf(1500), groupId1)
            def moneyHeldGroupLimit2 = new MoneyHeldGroupLimit(groupLimit2, BigDecimal.valueOf(1200), groupId2)

            def balance1 = BalanceHelper.makeBalance(balanceId1, SiteCurrency.SGD, BigDecimal.valueOf(500))
            def balance2 = BalanceHelper.makeBalance(balanceId2, SiteCurrency.AUD, BigDecimal.valueOf(600))

            def mca1 = BalanceHelper.makeMultiCurrencyAccountWithBalances(
                groupId1,
                "KID",
                BigDecimal.valueOf(1500),
                SiteCurrency.SGD,
                [balance1]
            )
            def mca2 = BalanceHelper.makeMultiCurrencyAccountWithBalances(
                groupId2,
                "KID",
                BigDecimal.valueOf(1200),
                SiteCurrency.AUD,
                [balance2]
            )

            def serializedData1 = "{\"profileId\":123,\"balanceId\":${balanceId1},\"groupId\":${groupId1}}"
            def serializedData2 = "{\"profileId\":123,\"balanceId\":${balanceId2},\"groupId\":${groupId2}}"

        when:
            profileGroupExcessFunds.execute(profileId)

        then:
            1 * getGroupLimit.execute(profileId) >> [moneyHeldGroupLimit1, moneyHeldGroupLimit2]
            1 * balanceClient.getMultiCurrencyAccountById(profileId, groupId1) >> Optional.of(mca1)
            1 * balanceClient.getMultiCurrencyAccountById(profileId, groupId2) >> Optional.of(mca2)
            2 * taskDataSerializer.serializeToJson(_ as MoveGroupExcessFundCommand) >>> [serializedData1, serializedData2]
            2 * tasksService.addTask(_ as ITasksService.AddTaskRequest) >> { ITasksService.AddTaskRequest request ->
                assert request.type == TaskType.MOVE_GROUP_EXCESS_FUND.name()
                assert request.data != null
                assert request.taskId != null
                assert request.runAfterTime != null
                return null
            }
    }

    def "should not schedule task when no applicable limits exist"() {
        given:
            def profileId = 123L

        when:
            profileGroupExcessFunds.execute(profileId)

        then:
            1 * getGroupLimit.execute(profileId) >> []
            0 * balanceClient.getMultiCurrencyAccountById(_, _)
            0 * taskDataSerializer.serializeToJson(_)
            0 * tasksService.addTask(_)
    }

    def "should only schedule tasks for balances with available amount greater than zero"() {
        given:
            def profileId = 123L
            def groupId = 789L
            def balanceId1 = 101L
            def balanceId2 = 102L
            def balanceId3 = 103L
            def groupLimit = new GroupLimit(BigDecimal.valueOf(1000), SiteCurrency.SGD, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, BigDecimal.valueOf(1500), groupId)

            def balance1 = BalanceHelper.makeBalance(balanceId1, SiteCurrency.SGD, BigDecimal.valueOf(500))  // Has available amount
            def balance2 = BalanceHelper.makeBalance(balanceId2, SiteCurrency.SGD, BigDecimal.ZERO)         // Zero available amount
            def balance3 = BalanceHelper.makeBalance(balanceId3, SiteCurrency.SGD, BigDecimal.valueOf(300)) // Has available amount

            def mca = BalanceHelper.makeMultiCurrencyAccountWithBalances(
                groupId,
                "KID",
                BigDecimal.valueOf(1500),
                SiteCurrency.SGD,
                [balance1, balance2, balance3]
            )

            def serializedData1 = "{\"profileId\":123,\"balanceId\":${balanceId1},\"groupId\":${groupId}}"
            def serializedData3 = "{\"profileId\":123,\"balanceId\":${balanceId3},\"groupId\":${groupId}}"

        when:
            profileGroupExcessFunds.execute(profileId)

        then:
            1 * getGroupLimit.execute(profileId) >> [moneyHeldGroupLimit]
            1 * balanceClient.getMultiCurrencyAccountById(profileId, groupId) >> Optional.of(mca)
            2 * taskDataSerializer.serializeToJson(_ as MoveGroupExcessFundCommand) >>> [serializedData1, serializedData3]
            2 * tasksService.addTask(_ as ITasksService.AddTaskRequest) >> { ITasksService.AddTaskRequest request ->
                assert request.type == TaskType.MOVE_GROUP_EXCESS_FUND.name()
                assert request.data != null
                assert request.taskId != null
                assert request.runAfterTime != null
                return null
            }
    }

    def "should not schedule tasks when MCA has no balances with available amounts"() {
        given:
            def profileId = 123L
            def groupId = 789L
            def balanceId1 = 101L
            def balanceId2 = 102L
            def groupLimit = new GroupLimit(BigDecimal.valueOf(1000), SiteCurrency.SGD, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, BigDecimal.valueOf(1500), groupId)

            def balance1 = BalanceHelper.makeBalance(balanceId1, SiteCurrency.SGD, BigDecimal.ZERO)
            def balance2 = BalanceHelper.makeBalance(balanceId2, SiteCurrency.SGD, BigDecimal.ZERO)

            def mca = BalanceHelper.makeMultiCurrencyAccountWithBalances(
                groupId,
                "KID",
                BigDecimal.valueOf(1500),
                SiteCurrency.SGD,
                [balance1, balance2]
            )

        when:
            profileGroupExcessFunds.execute(profileId)

        then:
            1 * getGroupLimit.execute(profileId) >> [moneyHeldGroupLimit]
            1 * balanceClient.getMultiCurrencyAccountById(profileId, groupId) >> Optional.of(mca)
            0 * taskDataSerializer.serializeToJson(_)
            0 * tasksService.addTask(_)
    }
}
