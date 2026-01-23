package com.transferwise.autotransfer.infrastructure.service.grouplimit

import com.transferwise.autotransfer.model.grouplimit.GroupLimit
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITaskDataSerializer
import com.transferwise.tasks.ITasksService
import spock.lang.Specification

class ProfileGroupExcessFundsSpec extends Specification {

    private GetGroupLimit getGroupLimit
    private ITaskDataSerializer taskDataSerializer
    private ITasksService tasksService
    private ProfileGroupExcessFunds profileGroupExcessFunds

    def setup() {
        getGroupLimit = Mock(GetGroupLimit)
        taskDataSerializer = Mock(ITaskDataSerializer)
        tasksService = Mock(ITasksService)
        profileGroupExcessFunds = new ProfileGroupExcessFunds(getGroupLimit, taskDataSerializer, tasksService)
    }

    def "should schedule tasks when applicable limits exist"() {
        given:
            def profileId = 123L
            def groupId1 = 789L
            def groupId2 = 790L
            def groupLimit1 = new GroupLimit(BigDecimal.valueOf(1000), SiteCurrency.SGD, "KID")
            def groupLimit2 = new GroupLimit(BigDecimal.valueOf(999), SiteCurrency.AUD, "KID")
            def moneyHeldGroupLimit1 = new MoneyHeldGroupLimit(groupLimit1, BigDecimal.valueOf(1500), groupId1)
            def moneyHeldGroupLimit2 = new MoneyHeldGroupLimit(groupLimit2, BigDecimal.valueOf(1200), groupId2)
            def serializedData1 = '{"profileId":123,"balanceId":null,"groupId":789}'
            def serializedData2 = '{"profileId":123,"balanceId":null,"groupId":790}'

        when:
            profileGroupExcessFunds.execute(profileId)

        then:
            1 * getGroupLimit.execute(profileId) >> [moneyHeldGroupLimit1, moneyHeldGroupLimit2]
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
            0 * taskDataSerializer.serializeToJson(_)
            0 * tasksService.addTask(_)
    }
}
