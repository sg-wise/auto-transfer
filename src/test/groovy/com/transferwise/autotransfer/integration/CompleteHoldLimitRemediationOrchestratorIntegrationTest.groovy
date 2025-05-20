package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.holdlimitexceeded.CloseLaunchpadTaskCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.autotransfer.tasks.TaskType
import java.time.Instant
import spock.lang.Unroll
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.verify
import com.transferwise.autotransfer.model.TransferFromBalanceReservationCommand

class CompleteHoldLimitRemediationOrchestratorIntegrationTest extends BaseIntegrationSpec {

    private static final Long PROFILE_ID = 10L
    private static final Long OTHER_PROFILE_ID = 22L

    def setup() {
        launchpadTaskRepository.deleteAll()
    }

    @Unroll
    def "Verify full pipeline works for Complete Hold Limit Remediation orchestration by scheduling transfer and closing all launchpad tasks when recipient Id is profile's external account"() {
        given:
            LaunchpadTask launchpadTask1 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
            LaunchpadTask launchpadTask2 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(2L).build())
            LaunchpadTask launchpadTask3 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(3L).build())
            LaunchpadTask closedLaunchpadTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(4L).closedAt(Instant.now()).build())
            LaunchpadTask otherProfileTask = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(OTHER_PROFILE_ID).balanceReservationId(5L).build())
            def launchpadTaskId = calledWithLaunchpadTaskId ? launchpadTask1.getId() : null
        and:
            doReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)).when(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID)
        when:
            completeHoldLimitRemediationOrchestrator.execute(PROFILE_ID, TestFixtures.TEST_RECIPIENT_ID, launchpadTaskId)
        then:
            def scheduleTransferTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name(), null)
            scheduleTransferTask.size() == 3
            def scheduleTransferCommand1 = jsonConverter.toObject(scheduleTransferTask[0].getData(), TransferFromBalanceReservationCommand.class)
            def scheduleTransferCommand2 = jsonConverter.toObject(scheduleTransferTask[1].getData(), TransferFromBalanceReservationCommand.class)
            def scheduleTransferCommand3 = jsonConverter.toObject(scheduleTransferTask[2].getData(), TransferFromBalanceReservationCommand.class)

            [scheduleTransferCommand1.profileId(),
             scheduleTransferCommand2.profileId(),
             scheduleTransferCommand3.profileId()].every { it == PROFILE_ID }

            [scheduleTransferCommand1.recipientId(),
             scheduleTransferCommand2.recipientId(),
             scheduleTransferCommand3.recipientId()].every { it == TestFixtures.TEST_RECIPIENT_ID }
            Set.of(scheduleTransferCommand1.balanceReservationId(), scheduleTransferCommand2.balanceReservationId(), scheduleTransferCommand3.balanceReservationId()).equals(Set.of(launchpadTask1.getBalanceReservationId(), launchpadTask2.getBalanceReservationId(), launchpadTask3.getBalanceReservationId()))

            def closeLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null)
            closeLaunchpadTask.size() == 3
            def closeLaunchpadCommand1 = jsonConverter.toObject(closeLaunchpadTask[0].getData(), CloseLaunchpadTaskCommand.class)
            def closeLaunchpadCommand2 = jsonConverter.toObject(closeLaunchpadTask[1].getData(), CloseLaunchpadTaskCommand.class)
            def closeLaunchpadCommand3 = jsonConverter.toObject(closeLaunchpadTask[2].getData(), CloseLaunchpadTaskCommand.class)
            Set.of(closeLaunchpadCommand1.launchpadTaskId(), closeLaunchpadCommand2.launchpadTaskId(),  closeLaunchpadCommand3.launchpadTaskId()).equals(Set.of(launchpadTask1.getId(), launchpadTask2.getId(), launchpadTask3.getId()))
            verify(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID) || true
        where:
            calledWithLaunchpadTaskId << [true, false]
    }

    def "Verify full pipeline works for Complete Hold Limit Remediation orchestration by scheduling transfer and closing one launchpad task when recipient Id is not profile's external account"() {
        given:
            def recipientId = 9L
            LaunchpadTask launchpadTask1 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
            launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(2L).build())
            launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(3L).build())
            def excessMoneyAccount = TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)
        and:
            doReturn(excessMoneyAccount).when(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID)
        when:
            completeHoldLimitRemediationOrchestrator.execute(PROFILE_ID, recipientId, launchpadTask1.getId())
        then:
            def closeLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
            closeLaunchpadTask.size() == 1
            def closeLaunchpadTaskCommand1 = jsonConverter.toObject(closeLaunchpadTask[0].getData(), CloseLaunchpadTaskCommand.class)
            closeLaunchpadTaskCommand1.launchpadTaskId() == launchpadTask1.getId()
            verify(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID) || true
    }

    def "Verify full pipeline works for Complete Hold Limit Remediation orchestration by scheduling transfer and closing one launchpad task when recipient does not have external account"() {
        given:
            def recipientId = 9L
            LaunchpadTask launchpadTask1 = launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
            launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(2L).build())
            launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(3L).build())
            def excessMoneyAccount = null
        and:
            doReturn(excessMoneyAccount).when(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID)
        when:
            completeHoldLimitRemediationOrchestrator.execute(PROFILE_ID, recipientId, launchpadTask1.getId())
        then:
            def closeLaunchpadTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.CLOSE_LAUNCHPAD_TASK.name(), null, 1)
            closeLaunchpadTask.size() == 1
            def closeLaunchpadTaskCommand1 = jsonConverter.toObject(closeLaunchpadTask[0].getData(), CloseLaunchpadTaskCommand.class)
            closeLaunchpadTaskCommand1.launchpadTaskId() == launchpadTask1.getId()
            verify(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID) || true
    }

    def "Verify full pipeline works for Complete Hold Limit Remediation orchestration throws Exception when no launchpadTaskId available for recipient which is not External Account"() {
        given:
            def recipientId = 9L
            launchpadTaskRepository.save(LaunchpadTask.builder().profileId(PROFILE_ID).balanceReservationId(1L).build())
        and:
            doReturn(TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)).when(asiaGatewayClient).getExcessMoneyAccount(PROFILE_ID)
        when:
            completeHoldLimitRemediationOrchestrator.execute(PROFILE_ID, recipientId, null)
        then:
            thrown(IllegalStateException)
    }
}
