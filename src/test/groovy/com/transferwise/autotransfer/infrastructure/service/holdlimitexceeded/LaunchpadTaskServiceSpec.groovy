package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import com.transferwise.fx.payment.SiteCurrency
import com.wise.service.task.client.TaskServiceClient
import com.wise.service.task.interfaces.Money
import com.wise.service.task.interfaces.TaskResourceType
import com.wise.service.task.interfaces.TaskStatus
import com.wise.service.task.interfaces.command.save_task.collect_excess_money_transfer_recipient.SaveCollectExcessMoneyTransferRecipientCommand
import java.time.Instant
import spock.lang.Specification
import spock.lang.Unroll

class LaunchpadTaskServiceSpec extends Specification {

    LaunchpadTaskService launchpadTaskService
    LaunchpadTaskRecordService launchpadTaskRecordService = Mock()
    TaskServiceClient taskServiceClient = Mock()
    NotificationHandlerService notificationHandlerService = Mock()
    INotificationServiceClient notificationClient = Mock(INotificationServiceClient)

    def setup() {
        launchpadTaskService = new LaunchpadTaskService(launchpadTaskRecordService, taskServiceClient, notificationHandlerService, notificationClient)
    }

    @Unroll
    def "getLaunchpadTask works as expected"() {
        given:
            Long launchpadTaskId = 1L
            Long profileId = 2L
            Long balanceReservationId = reservationId
            LaunchpadTask launchpadTask = aLaunchpadTask(launchpadTaskId, profileId, balanceReservationId, Instant.now().minusSeconds(20), Instant.now(), null)
        when:
            def returnedLaunchpadTask = launchpadTaskService.getLaunchpadTask(launchpadTaskId)
        then:
            1 * launchpadTaskRecordService.getLaunchpadTaskById(launchpadTaskId) >> launchpadTask
            returnedLaunchpadTask.getBalanceReservationId() == balanceReservationId
        where:
            reservationId << [3L, null]
    }

    @Unroll
    def "openLaunchpadTask works as expected"() {
        given:
            Long launchpadTaskId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            Money launchpadTaskAmount = new Money(SiteCurrency.MYR, BigDecimal.TEN)
            Long transferId = 4L
            LaunchpadTask launchpadTask = aNewLaunchpadTask(launchpadTaskId, profileId, balanceReservationId, Instant.now())
            Optional<LaunchpadTask> existingTask = taskExists ? Optional.of(launchpadTask) : Optional.empty() as Optional<LaunchpadTask>
            Long shouldCreateNewTask = taskExists ? 0L : 1L
            def command = CreateMessageCommand.builder().id("1231").notificationId("myr-limit-transfer-requires-action").build()
        when:
            launchpadTaskService.openLaunchpadTask(profileId, balanceReservationId, launchpadTaskAmount, transferId)
        then:
            1 * launchpadTaskRecordService.getLaunchpadTaskByBalanceReservationId(balanceReservationId) >> existingTask
            shouldCreateNewTask * launchpadTaskRecordService.createLaunchpadTaskEntry(profileId, balanceReservationId) >> launchpadTask
            1 * taskServiceClient.saveTask({
                it instanceof SaveCollectExcessMoneyTransferRecipientCommand
                it.resource.id == "1"
                it.resource.type == TaskResourceType.HOLD_LIMIT_EXCEEDED
                it.resource.createdOn == launchpadTask.createdAt
                it.resource.updatedOn == launchpadTask.updatedAt
                it.status == TaskStatus.NEW
                it.assignee.profileId == Optional.of(profileId)
                it.completedOn == null
                it.money == launchpadTaskAmount
                it.transferId == transferId
            } as SaveCollectExcessMoneyTransferRecipientCommand)
            1 * notificationHandlerService.buildNotificationCommandForBalanceReservation(profileId, launchpadTaskId, launchpadTaskAmount.getAmount(), launchpadTaskAmount.getCurrency()) >> command
            1 * notificationClient.sendNotification(command)
        where:
            taskExists << [true, false]
    }

    def "closeLaunchpadTask works as expected"() {
        given:
            Long launchpadTaskId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            LaunchpadTask launchpadTask = aLaunchpadTask(launchpadTaskId, profileId, balanceReservationId, Instant.now().minusSeconds(20), Instant.now(), Instant.now())
        when:
            launchpadTaskService.closeLaunchpadTask(launchpadTaskId)
        then:
            1 * launchpadTaskRecordService.markLaunchpadTaskEntryAsClosed(launchpadTaskId) >> launchpadTask
            1 * taskServiceClient.saveTask({
                it instanceof SaveCollectExcessMoneyTransferRecipientCommand
                it.resource.id == "1"
                it.resource.type == TaskResourceType.HOLD_LIMIT_EXCEEDED
                it.resource.createdOn == launchpadTask.createdAt
                it.resource.updatedOn == launchpadTask.closedAt
                it.status == TaskStatus.COMPLETED
                it.assignee.profileId == Optional.of(profileId)
                it.completedOn == launchpadTask.closedAt
                it.money == null
                it.transferId == null
            } as SaveCollectExcessMoneyTransferRecipientCommand)
    }

    private static aNewLaunchpadTask(Long launchpadTaskId, Long profileId, Long balanceReservationId, Instant createdAt) {
        return aLaunchpadTask(launchpadTaskId, profileId, balanceReservationId, createdAt, createdAt, null)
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
