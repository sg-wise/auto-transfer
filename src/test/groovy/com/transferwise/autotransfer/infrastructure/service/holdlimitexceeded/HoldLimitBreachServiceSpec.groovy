package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.utils.HoldLimitBreachFactory
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.service.task.client.TaskServiceClient
import com.wise.service.task.interfaces.Money
import com.wise.service.task.interfaces.TaskResourceType
import com.wise.service.task.interfaces.TaskStatus
import com.wise.service.task.interfaces.command.save_task.collect_excess_money_transfer_recipient.SaveCollectExcessMoneyTransferRecipientCommand
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Instant

class HoldLimitBreachServiceSpec extends Specification {

    HoldLimitBreachService holdLimitBreachService
    HoldLimitBreachRecordService holdLimitBreachRecordService = Mock()
    TaskServiceClient taskServiceClient = Mock()
    NotificationHandlerService notificationHandlerService = Mock()
    INotificationServiceClient notificationClient = Mock(INotificationServiceClient)
    ProfileService profileService = Mock(ProfileService)

    def setup() {
        holdLimitBreachService = new HoldLimitBreachService(holdLimitBreachRecordService, taskServiceClient, notificationHandlerService, notificationClient, profileService)
    }

    @Unroll
    def "getHoldLimitBreach works as expected"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = reservationId
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, Instant.now().minusSeconds(20), Instant.now(), null)
        when:
            def returnedHoldLimitBreach = holdLimitBreachService.getHoldLimitBreach(holdLimitBreachId)
        then:
            1 * holdLimitBreachRecordService.getHoldLimitBreachById(holdLimitBreachId) >> holdLimitBreach
            returnedHoldLimitBreach.getBalanceReservationId() == balanceReservationId
        where:
            reservationId << [3L, null]
    }

    @Unroll
    def "openHoldLimitBreach works as expected"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            Money holdLimitBreachTaskAmount = new Money(SiteCurrency.MYR, BigDecimal.TEN)
            Long transferId = 4L

            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId])
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aNewLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, Instant.now())
            Optional<HoldLimitBreach> existingTask = taskExists ? Optional.of(holdLimitBreach) : Optional.empty() as Optional<HoldLimitBreach>
            Long shouldCreateNewTask = taskExists ? 0L : 1L
            def command = CreateMessageCommand.builder().id("1231").notificationId("myr-limit-transfer-requires-action").build()
        when:
            holdLimitBreachService.openHoldLimitBreach(profileId, balanceReservationId, holdLimitBreachTaskAmount, transferId)
        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(balanceReservationId) >> existingTask
            shouldCreateNewTask * holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachTaskAmount) >> holdLimitBreach
            1 * taskServiceClient.saveTask({
                it instanceof SaveCollectExcessMoneyTransferRecipientCommand
                it.resource.id == "1"
                it.resource.type == TaskResourceType.HOLD_LIMIT_EXCEEDED
                it.resource.createdOn == holdLimitBreach.createdAt
                it.resource.updatedOn == holdLimitBreach.updatedAt
                it.status == TaskStatus.NEW
                it.assignee.profileId == Optional.of(profileId)
                it.completedOn == null
                it.money == holdLimitBreachTaskAmount
                it.transferId == transferId
            } as SaveCollectExcessMoneyTransferRecipientCommand)
            1 * notificationHandlerService.buildNotificationCommandForBalanceReservation(profileId, profile.getUserId(), holdLimitBreachId, holdLimitBreachTaskAmount.getAmount(), holdLimitBreachTaskAmount.getCurrency()) >> command
            1 * notificationClient.sendNotification(command)
        where:
            taskExists << [true, false]
    }

    def "closeHoldLimitBreach works as expected"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, Instant.now().minusSeconds(20), Instant.now(), Instant.now())
        when:
            holdLimitBreachService.closeHoldLimitBreachTask(holdLimitBreachId, null)
        then:
            1 * holdLimitBreachRecordService.markHoldLimitBreachAsClosed(holdLimitBreachId, null) >> holdLimitBreach
            1 * taskServiceClient.saveTask({
                it instanceof SaveCollectExcessMoneyTransferRecipientCommand
                it.resource.id == "1"
                it.resource.type == TaskResourceType.HOLD_LIMIT_EXCEEDED
                it.resource.createdOn == holdLimitBreach.createdAt
                it.resource.updatedOn == holdLimitBreach.closedAt
                it.status == TaskStatus.COMPLETED
                it.assignee.profileId == Optional.of(profileId)
                it.completedOn == holdLimitBreach.closedAt
                it.money == null
                it.transferId == null
            } as SaveCollectExcessMoneyTransferRecipientCommand)
    }

}
