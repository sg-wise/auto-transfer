package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.api.holdlimitexceeded.HoldLimitBreachTransformCommand
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreach
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachClosingReason
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachState
import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachTransformer
import com.transferwise.autotransfer.client.feature.Features
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitBreachUpdateEvent
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach
import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.util.Feature
import com.transferwise.autotransfer.utils.HoldLimitBreachFactory
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.wise.balance.interfaces.vo.MoneyValue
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
    Features features = Mock(Features)
    IKafkaHelper kafkaHelper = Mock(IKafkaHelper)
    PublicHoldLimitBreachTransformer publicHoldLimitBreachTransformer = Mock(PublicHoldLimitBreachTransformer)

    def setup() {
        holdLimitBreachService = new HoldLimitBreachService(holdLimitBreachRecordService, taskServiceClient, notificationHandlerService, notificationClient, profileService, features, kafkaHelper, publicHoldLimitBreachTransformer)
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
    def "openHoldLimitBreach when feature is disabled saves task and sends notification with correct notification ID for #profileCountry"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            Money holdLimitBreachTaskAmount = new Money(SiteCurrency.MYR, BigDecimal.TEN)
            Long transferId = 4L
            MoneyValue limitAmount = new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.MYR)
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(10), SiteCurrency.MYR)
            String creatorClientId = "partner-cards"

            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, country: profileCountry])
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aNewLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, Instant.now())
            Optional<HoldLimitBreach> existingTask = taskExists ? Optional.of(holdLimitBreach) : Optional.empty() as Optional<HoldLimitBreach>
            Long shouldCreateNewTask = taskExists ? 0L : 1L
            def command = CreateMessageCommand.builder().id("1231").notificationId(expectedNotificationId).build()
        when:
            holdLimitBreachService.openHoldLimitBreach(profileId, balanceReservationId, holdLimitBreachTaskAmount, transferId, limitAmount, excessAmount, creatorClientId)
        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * features.assignForProfile(Feature.WP_HOLD_LIMIT_REMEDIATION_ENABLED, profileId) >> false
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
            1 * notificationHandlerService.buildNotificationCommandForBalanceReservation({
                it.profileId == profileId
                it.userId == profile.getUserId()
                it.launchpadTaskId == holdLimitBreachId
                it.transferId == transferId
                it.reservationAmount == holdLimitBreachTaskAmount.getAmount()
                it.reservationCurrency == holdLimitBreachTaskAmount.getCurrency()
                it.excessAmount.amount == excessAmount.getValue()
                it.excessAmount.currency == excessAmount.getCurrency().name()
                it.limitAmount.amount == limitAmount.getValue()
                it.limitAmount.currency == limitAmount.getCurrency().name()
                it.notificationId == expectedNotificationId
            }) >> command
            1 * notificationClient.sendNotification(command)
            0 * kafkaHelper.sendTransactionalJsonMessage(*_)
        where:
            taskExists | profileCountry | expectedNotificationId
            true       | Country.SG     | "sgd-limit-transfer-requires-action"
            false      | Country.SG     | "sgd-limit-transfer-requires-action"
            true       | Country.MY     | "myr-limit-transfer-requires-action"
            false      | Country.MY     | "myr-limit-transfer-requires-action"
    }

    @Unroll
    def "openHoldLimitBreach when feature is enabled sends kafka event instead of saving task and notification"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            Money holdLimitBreachTaskAmount = new Money(SiteCurrency.MYR, BigDecimal.TEN)
            Long transferId = 4L
            MoneyValue limitAmount = new MoneyValue(BigDecimal.valueOf(100), SiteCurrency.MYR)
            MoneyValue excessAmount = new MoneyValue(BigDecimal.valueOf(10), SiteCurrency.MYR)
            String creatorClientId = "partner-cards"
            Instant now = Instant.now()

            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId])
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aNewLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, now)
            Optional<HoldLimitBreach> existingTask = taskExists ? Optional.of(holdLimitBreach) : Optional.empty() as Optional<HoldLimitBreach>
            Long shouldCreateNewTask = taskExists ? 0L : 1L
            PublicHoldLimitBreach publicHoldLimitBreach = PublicHoldLimitBreach.builder()
                .id(holdLimitBreachId).profileId(profileId).amount(holdLimitBreachTaskAmount.getAmount()).currency(holdLimitBreachTaskAmount.getCurrency().name())
                .createdAt(now).updatedAt(now).closingReason(null).state(PublicHoldLimitBreachState.OPEN).build()
        when:
            holdLimitBreachService.openHoldLimitBreach(profileId, balanceReservationId, holdLimitBreachTaskAmount, transferId, limitAmount, excessAmount, creatorClientId)
        then:
            0 * profileService.getProfileById(profileId)
            1 * features.assignForProfile(Feature.WP_HOLD_LIMIT_REMEDIATION_ENABLED, profileId) >> true
            1 * holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(balanceReservationId) >> existingTask
            shouldCreateNewTask * holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachTaskAmount) >> holdLimitBreach
            1 * publicHoldLimitBreachTransformer.toPresentation(new HoldLimitBreachTransformCommand(holdLimitBreach)) >> publicHoldLimitBreach
            1 * kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_HOLD_LIMIT_BREACH_UPDATE, {
                it instanceof HoldLimitBreachUpdateEvent
                it.id() == holdLimitBreachId
                it.profileId() == profileId
                it.state() == PublicHoldLimitBreachState.OPEN
                it.closingReason() == null
            } as HoldLimitBreachUpdateEvent, profileId.toString())
            0 * taskServiceClient.saveTask(*_)
            0 * notificationHandlerService.buildNotificationCommandForBalanceReservation(*_)
            0 * notificationClient.sendNotification(*_)
        where:
            taskExists << [true, false]
    }

    def "closeHoldLimitBreach when feature is disabled saves task"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, Instant.now().minusSeconds(20), Instant.now(), Instant.now())
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, creatorClientId: "tigerbrokers-cards"])
        when:
            holdLimitBreachService.closeHoldLimitBreachTask(holdLimitBreachId, null)
        then:
            1 * holdLimitBreachRecordService.markHoldLimitBreachAsClosed(holdLimitBreachId, null) >> holdLimitBreach
            1 * profileService.getProfileById(profileId) >> profile
            1 * features.assignForProfile(Feature.WP_HOLD_LIMIT_REMEDIATION_ENABLED, profileId) >> false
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
            0 * kafkaHelper.sendTransactionalJsonMessage(*_)
    }

    def "closeHoldLimitBreach when feature is enabled and creatorClientId is not null sends kafka event instead of saving task"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            Instant createdAt = Instant.now().minusSeconds(20)
            Instant closedAt = Instant.now()
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, createdAt, closedAt, closedAt)
            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, creatorClientId: "tigerbrokers-cards"])
            PublicHoldLimitBreach publicHoldLimitBreach = PublicHoldLimitBreach.builder()
                .id(holdLimitBreachId).profileId(profileId).amount(null).currency(null)
                .createdAt(createdAt).updatedAt(closedAt).closingReason(PublicHoldLimitBreachClosingReason.AUTOMATICALLY_RESOLVED).state(PublicHoldLimitBreachState.CLOSED).build()
        when:
            holdLimitBreachService.closeHoldLimitBreachTask(holdLimitBreachId, null)
        then:
            1 * holdLimitBreachRecordService.markHoldLimitBreachAsClosed(holdLimitBreachId, null) >> holdLimitBreach
            1 * profileService.getProfileById(profileId) >> profile
            1 * features.assignForProfile(Feature.WP_HOLD_LIMIT_REMEDIATION_ENABLED, profileId) >> true
            1 * publicHoldLimitBreachTransformer.toPresentation(new HoldLimitBreachTransformCommand(holdLimitBreach)) >> publicHoldLimitBreach
            1 * kafkaHelper.sendTransactionalJsonMessage(KafkaTopics.AUTO_TRANSFER_OUT_HOLD_LIMIT_BREACH_UPDATE, {
                it instanceof HoldLimitBreachUpdateEvent
                it.id() == holdLimitBreachId
                it.profileId() == profileId
                it.state() == PublicHoldLimitBreachState.CLOSED
                it.closingReason() == PublicHoldLimitBreachClosingReason.AUTOMATICALLY_RESOLVED
            } as HoldLimitBreachUpdateEvent, profileId.toString())
            0 * taskServiceClient.saveTask(*_)
    }

    def "openHoldLimitBreach when feature is disabled handles null limitAmount and excessAmount for backward compatibility"() {
        given:
            Long holdLimitBreachId = 1L
            Long profileId = 2L
            Long balanceReservationId = 3L
            Money holdLimitBreachTaskAmount = new Money(SiteCurrency.MYR, BigDecimal.TEN)
            Long transferId = 4L
            MoneyValue limitAmount = null
            MoneyValue excessAmount = null
            String creatorClientId = "tigerbrokers-cards"

            Profile profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.MY])
            HoldLimitBreach holdLimitBreach = HoldLimitBreachFactory.aNewLaunchpadTask(holdLimitBreachId, profileId, balanceReservationId, Instant.now())
            def command = CreateMessageCommand.builder().id("1231").notificationId("myr-limit-transfer-requires-action").build()
        when:
            holdLimitBreachService.openHoldLimitBreach(profileId, balanceReservationId, holdLimitBreachTaskAmount, transferId, limitAmount, excessAmount, creatorClientId)
        then:
            1 * profileService.getProfileById(profileId) >> profile
            1 * features.assignForProfile(Feature.WP_HOLD_LIMIT_REMEDIATION_ENABLED, profileId) >> false
            1 * holdLimitBreachRecordService.getHoldLimitBreachByBalanceReservationId(balanceReservationId) >> Optional.empty()
            1 * holdLimitBreachRecordService.createHoldLimitBreachEntry(profileId, balanceReservationId, holdLimitBreachTaskAmount) >> holdLimitBreach
            1 * taskServiceClient.saveTask({
                it instanceof SaveCollectExcessMoneyTransferRecipientCommand
                it.resource.id == "1"
                it.resource.type == TaskResourceType.HOLD_LIMIT_EXCEEDED
                it.status == TaskStatus.NEW
                it.money == holdLimitBreachTaskAmount
                it.transferId == transferId
            } as SaveCollectExcessMoneyTransferRecipientCommand)
            1 * notificationHandlerService.buildNotificationCommandForBalanceReservation({
                it.profileId == profileId
                it.userId == profile.getUserId()
                it.launchpadTaskId == holdLimitBreachId
                it.transferId == transferId
                it.reservationAmount == holdLimitBreachTaskAmount.getAmount()
                it.reservationCurrency == holdLimitBreachTaskAmount.getCurrency()
                it.excessAmount == null
                it.limitAmount == null
                it.notificationId == "myr-limit-transfer-requires-action"
            }) >> command
            1 * notificationClient.sendNotification(command)
            0 * kafkaHelper.sendTransactionalJsonMessage(*_)
    }

}
