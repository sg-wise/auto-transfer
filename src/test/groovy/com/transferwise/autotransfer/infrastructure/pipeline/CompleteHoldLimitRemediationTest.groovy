package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.infrastructure.pipeline.holdlimitexceeded.CompleteHoldLimitRemediation
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.LaunchpadTaskFactory
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import java.time.Instant
import spock.lang.Specification

class CompleteHoldLimitRemediationTest extends Specification {

    CompleteHoldLimitRemediation completeHoldLimitRemediation
    LaunchpadTaskService launchpadTaskService = Mock()
    ITasksService tasksService = Mock()
    TaskDataSerializer taskDataSerializer = Mock()

    def setup() {
        completeHoldLimitRemediation = new CompleteHoldLimitRemediation(launchpadTaskService, taskDataSerializer, tasksService)
    }

    def "the pipeline works as expected"() {
        given:
            Long launchpadTaskId = 4L
            Long recipientId = 11L
            def launchpadTask = LaunchpadTaskFactory.aLaunchpadTask(launchpadTaskId, 1L, 99L, Instant.now().minusSeconds(20), Instant.now(), null)
        when:
            completeHoldLimitRemediation.execute(new CompleteHoldLimitRemediationCommand(launchpadTaskId, recipientId))
        then:
            1 * launchpadTaskService.getLaunchpadTask(launchpadTaskId) >> launchpadTask
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.CLOSE_LAUNCHPAD_TASK.name())
            })
    }

}
