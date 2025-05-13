package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService
import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.autotransfer.tasks.TaskType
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
            def launchpadTask = aLaunchpadTask(launchpadTaskId, 1L, null, Instant.now().minusSeconds(20), Instant.now(), null)
        when:
            completeHoldLimitRemediation.execute(new CompleteHoldLimitRemediationCommand(launchpadTaskId))
        then:
            1 * launchpadTaskService.getLaunchpadTask(launchpadTaskId) >> launchpadTask
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.CLOSE_LAUNCHPAD_TASK.name())
            })
    }

    private static aLaunchpadTask(Long launchpadTaskId, Long profileId, Long balanceReservationId, Instant createdAt, Instant updatedAt, Instant closedAt) {
        return LaunchpadTask.builder().id(launchpadTaskId)
            .profileId(profileId)
            .balanceReservationId(balanceReservationId)
            .createdAt(createdAt)
            .updatedAt(updatedAt)
            .closedAt(closedAt)
            .build()
    }
}
