package com.transferwise.autotransfer.integration


import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask
import com.transferwise.autotransfer.tasks.TaskType
import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.doNothing
import static org.mockito.Mockito.times
import static org.mockito.Mockito.verify

class CloseLaunchpadTaskIntegrationTest extends BaseIntegrationSpec {

    def "Verify full pipeline works for CloseLaunchpadTaskCommand"() {
        given:
            def profileId = 11L
            def reservationId = 3L
            LaunchpadTask launchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(profileId).balanceReservationId(reservationId).build())
        and:
            launchpadTask.getClosedAt() == null
        and:
            doNothing().when(taskServiceClient).saveTask(any())
        when:
            testTaskHelper.submitTask(TaskType.CLOSE_LAUNCHPAD_TASK.name(),
                null,
                new CloseLaunchpadTaskCommand(launchpadTask.getId()))
        then:
            testTaskHelper.waitForTaskToFinish(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)
        and:
            verify(taskServiceClient, times(1)).saveTask(any())
            launchpadTaskRepository.findLaunchpadTaskById(launchpadTask.getId()).getClosedAt() != null
    }
}
