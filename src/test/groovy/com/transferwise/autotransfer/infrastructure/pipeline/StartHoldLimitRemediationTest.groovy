package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CreateBalanceReservation
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.StartHoldLimitRemediation
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import spock.lang.Specification

class StartHoldLimitRemediationTest extends Specification {

    StartHoldLimitRemediation startHoldLimitRemediation
    AsiaGatewayClient asiaGatewayClient = Mock()
    AccountDetailsClient accountDetailsClient = Mock()
    NotificationHandlerService notificationHandlerService = Mock()
    INotificationServiceClient notificationServiceClient = Mock()
    ProfileService profileService = Mock()
    CreateBalanceReservation createBalanceReservation = Mock()
    TaskDataSerializer taskDataSerializer = Mock()
    ITasksService tasksService = Mock()

    def setup() {
        startHoldLimitRemediation = new StartHoldLimitRemediation(asiaGatewayClient, accountDetailsClient, notificationHandlerService, notificationServiceClient, profileService, createBalanceReservation, taskDataSerializer, tasksService)
    }

    def "pipeline works as expected when valid external account already exists"() {
        given:
            Long profileId = 1L
            Long externalAccountRecipientId = 5L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long transferId = 5L
            Long balanceId = 88L
            Long groupId = 77L
            Long balanceReservationId = 99L
            String reservationIdempotencyId = "abcd"
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId, false)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: externalAccountRecipientId)
            1 * accountDetailsClient.getAccount(externalAccountRecipientId) >> AccountFactory.anAccount(profileId, SiteCurrency.MYR)
            1 * profileService.getProfileById(profileId) >> ProfileFactory.aProfileWithProperties(profileId: profileId, country: Country.MY)
            0 * asiaGatewayClient.deleteExcessMoneyAccount(profileId)
            0 * notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(_, _, _)
            0 * notificationServiceClient.sendNotification(_)
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            0 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })
    }

    def "pipeline works as expected when no external account present"() {
        given:
            Long profileId = 1L
            Long transferId = 3L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long balanceId = 88L
            Long groupId = 77L
            Long balanceReservationId = 99L
            String reservationIdempotencyId = "abcd"
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId, false)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> null
            0 * accountDetailsClient.getAccount(_)
            0 * profileService.getProfileById(profileId)
            0 * asiaGatewayClient.deleteExcessMoneyAccount(profileId)
            0 * notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(_, _, _)
            0 * notificationServiceClient.sendNotification(_)
            0 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })
    }

    def "pipeline works as expected when invalid external account is present"() {
        given:
            Long profileId = 1L
            Long transferId = 3L
            Long externalAccountRecipientId = 5L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long balanceId = 88L
            Long groupId = 77L
            Long balanceReservationId = 99L
            String reservationIdempotencyId = "abcd"
            Profile profile = ProfileFactory.aProfileWithProperties(profileId: profileId, country: Country.MY)
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId, false)
            def command = CreateMessageCommand.builder().id("1231").notificationId("myr-limit-external-account-deleted").profileId(profileId).build()
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: externalAccountRecipientId)
            1 * profileService.getProfileById(profileId) >> ProfileFactory.aProfileWithProperties(profileId: profileId, country: Country.MY)
            2 * accountDetailsClient.getAccount(externalAccountRecipientId) >> AccountFactory.anAccount(profileId, SiteCurrency.SGD)
            1 * asiaGatewayClient.deleteExcessMoneyAccount(profileId)
            1 * notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(profileId, profile.getUserId(), SiteCurrency.SGD) >> command
            1 * notificationServiceClient.sendNotification(command)
            0 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })
    }

    def "pipeline works as expected when disableAutoTransfer is true"() {
        given:
            Long profileId = 1L
            Long transferId = 3L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long balanceId = 88L
            Long groupId = 77L
            Long balanceReservationId = 99L
            String reservationIdempotencyId = "abcd"
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId, true)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            0 * asiaGatewayClient.getExcessMoneyAccount(_)
            0 * accountDetailsClient.getAccount(_)
            0 * profileService.getProfileById(_)
            0 * asiaGatewayClient.deleteExcessMoneyAccount(_)
            0 * notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(_, _, _)
            0 * notificationServiceClient.sendNotification(_)
            0 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })
    }
}
