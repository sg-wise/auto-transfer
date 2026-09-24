package com.transferwise.autotransfer.infrastructure.pipeline

import com.google.common.collect.ImmutableSet
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient
import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.config.ExcessMoneyRefundRule
import com.transferwise.autotransfer.config.notification.restricted.SetExternalAccountToRestoreMca
import com.transferwise.autotransfer.factory.AccountFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationLogService
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationService
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.CreateBalanceReservation
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.StartHoldLimitRemediation
import com.transferwise.autotransfer.factory.TestLimitProvider
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.MCADeactivationLog
import com.transferwise.autotransfer.service.messaging.notification.Notification
import com.transferwise.autotransfer.service.messaging.notification.NotificationService
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Profile
import com.transferwise.profile.interfaces.ProfileType
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import com.wise.balance.interfaces.vo.MoneyValue
import com.wise.balance.interfaces.vo.v4.BalanceValue
import spock.lang.Specification

import java.time.ZoneId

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
    GetExcessMoney getExcessMoney = Mock()
    BalanceService balanceService = Mock()
    NotificationService notificationService = Mock()
    MCADeactivationLogService mcaDeactivationLogService = Mock()
    MCADeactivationService mcaDeactivationService = Mock()

    def setup() {
        startHoldLimitRemediation = new StartHoldLimitRemediation(
            asiaGatewayClient,
            accountDetailsClient,
            notificationHandlerService,
            notificationServiceClient,
            profileService,
            createBalanceReservation,
            taskDataSerializer,
            tasksService,
            getExcessMoney,
            balanceService,
            notificationService,
            mcaDeactivationLogService,
            mcaDeactivationService
        )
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
            Profile profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * getExcessMoney.execute(profileId) >> Optional.of(anExcessMoneyAccount(new MoneyValue(100.00, SiteCurrency.MYR), profile))
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: externalAccountRecipientId)
            1 * accountDetailsClient.getAccount(externalAccountRecipientId) >> AccountFactory.anAccount(profileId, SiteCurrency.MYR)
            1 * profileService.getProfileById(profileId) >> profile
            1 * mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> true
            1 * mcaDeactivationService.activateMcaWithSafeDepositAccountActivation(profileId)
            1 * mcaDeactivationLogService.log(profileId, MCADeactivationLog.activationStatus.ACTIVATE)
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
            Profile profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * getExcessMoney.execute(profileId) >> Optional.of(anExcessMoneyAccount(new MoneyValue(100.00, SiteCurrency.MYR), profile))
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> null
            1 * mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> false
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
            Profile profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId)
            def command = CreateMessageCommand.builder().id("1231").notificationId("myr-limit-external-account-deleted").profileId(profileId).build()
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * getExcessMoney.execute(profileId) >> Optional.of(anExcessMoneyAccount(new MoneyValue(100.00, SiteCurrency.MYR), profile))
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, launchpadTaskAmountCurrency, launchpadTaskAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: externalAccountRecipientId)
            1 * profileService.getProfileById(profileId) >> ProfileFactory.aProfileWithProperties(profileId: profileId, country: Country.MY)
            2 * accountDetailsClient.getAccount(externalAccountRecipientId) >> AccountFactory.anAccount(profileId, SiteCurrency.SGD)
            1 * asiaGatewayClient.deleteExcessMoneyAccount(profileId)
            1 * notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(profileId, profile.getUserId(), SiteCurrency.SGD) >> command
            1 * notificationServiceClient.sendNotification(command)
            1 * mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> false
            0 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.TRANSFER_FROM_BALANCE_RESERVATION.name())
            })
            1 * tasksService.addTask({ task ->
                task.getType().equals(TaskType.OPEN_LAUNCHPAD_TASK.name())
            })
    }

    def "pipeline skips processing when no excess money exists"() {
        given:
            Long profileId = 1L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long transferId = 5L
            Long balanceId = 88L
            Long groupId = 77L
            String reservationIdempotencyId = "abcd"
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * getExcessMoney.execute(profileId) >> Optional.empty()
            0 * mcaDeactivationLogService.latestLogIsDeactivate(_)
            0 * createBalanceReservation.reserve(_, _, _, _, _, _)
            0 * asiaGatewayClient.getExcessMoneyAccount(_)
            0 * accountDetailsClient.getAccount(_)
            0 * profileService.getProfileById(_)
            0 * asiaGatewayClient.deleteExcessMoneyAccount(_)
            0 * notificationHandlerService.buildNotificationCommandForDeletingInvalidExternalAccount(_, _, _)
            0 * notificationServiceClient.sendNotification(_)
            0 * tasksService.addTask(_)
    }

    def "sends Slack notification when balance is insufficient for SGD limit"() {
        given:
            Long profileId = 123L
            Long userId = 456L
            BigDecimal excessAmountValue = BigDecimal.valueOf(1000)
            SiteCurrency depositCurrency = SiteCurrency.SGD
            Long transferId = 789L
            Long balanceId = 111L
            Long groupId = 222L
            String reservationIdempotencyId = "test-idempotency"
            Long balanceReservationId = 999L
            Profile profile = ProfileFactory.aProfileWithProperties(id: profileId, userId: userId, country: Country.SG)

            MoneyValue excessAmount = new MoneyValue(excessAmountValue, depositCurrency)
            ExcessMoney excessMoney = anExcessMoneyAccount(excessAmount, profile)

            BalanceValue selectedBalance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500L), SiteCurrency.USD)
            selectedBalance.groupId = groupId
            selectedBalance.id = balanceId

            MoneyValue reservedAmount = new MoneyValue(BigDecimal.valueOf(500), SiteCurrency.USD)
            BalanceService.BalanceToReserve balanceToReserve = new BalanceService.BalanceToReserve(
                selectedBalance,
                reservedAmount,
                true // Balance is insufficient
            )

            def command = new StartHoldLimitRemediationCommand(
                profileId,
                excessAmountValue,
                depositCurrency,
                transferId,
                balanceId,
                groupId,
                reservationIdempotencyId
            )

        when:
            startHoldLimitRemediation.execute(command)

        then:
            1 * getExcessMoney.execute(profileId) >> Optional.of(excessMoney)
            1 * mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> false
            1 * balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount) >> Optional.of(balanceToReserve)
            1 * profileService.getProfileById(profileId) >> profile
            1 * notificationService.notify({ Notification notification ->
                notification.username == "auto-transfer" &&
                notification.channel == "#sg-balance-limit-cs-handling" &&
                notification.text.contains("Insufficient balance") &&
                notification.text.contains("1000") &&
                notification.text.contains("500")
            })
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, SiteCurrency.USD, BigDecimal.valueOf(500), reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> null
    }

    def "does not send Slack notification when balance is sufficient for SGD limit"() {
        given:
            Long profileId = 123L
            Long userId = 456L
            BigDecimal excessAmountValue = BigDecimal.valueOf(1000)
            SiteCurrency depositCurrency = SiteCurrency.SGD
            Long transferId = 789L
            Long balanceId = 111L
            Long groupId = 222L
            String reservationIdempotencyId = "test-idempotency"
            Long balanceReservationId = 999L
            Profile profile = ProfileFactory.aProfileWithProperties(id: profileId, userId: userId, country: Country.SG)

            MoneyValue excessAmount = new MoneyValue(excessAmountValue, depositCurrency)
            ExcessMoney excessMoney = anExcessMoneyAccount(excessAmount, profile)

            BalanceValue selectedBalance = BalanceHelper.makeBalanceValue(BigDecimal.valueOf(1500L), SiteCurrency.SGD)
            selectedBalance.groupId = groupId
            selectedBalance.id = balanceId

            BalanceService.BalanceToReserve balanceToReserve = new BalanceService.BalanceToReserve(
                selectedBalance,
                excessAmount,
                false // Balance is sufficient
            )

            def command = new StartHoldLimitRemediationCommand(
                profileId,
                excessAmountValue,
                depositCurrency,
                transferId,
                balanceId,
                groupId,
                reservationIdempotencyId
            )

        when:
            startHoldLimitRemediation.execute(command)

        then:
            1 * getExcessMoney.execute(profileId) >> Optional.of(excessMoney)
            1 * mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> false
            1 * balanceService.getBalanceToReserveForExcessMoney(profileId, excessAmount) >> Optional.of(balanceToReserve)
            0 * profileService.getProfileById(_)
            0 * notificationService.notify(_ as Notification)
            1 * createBalanceReservation.reserve(profileId, balanceId, groupId, depositCurrency, excessAmountValue, reservationIdempotencyId) >> balanceReservationId
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> null
    }

    def "pipeline skips processing when excess money exists but does not exceed remediation trigger threshold"() {
        given:
            Long profileId = 1L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long transferId = 5L
            Long balanceId = 88L
            Long groupId = 77L
            String reservationIdempotencyId = "abcd"
            Profile profile = ProfileFactory.aProfileWithProperties(id: profileId, country: Country.MY)

            def microBreachExcessMoney = anExcessMoneyAccountWithRemediationTrigger(
                new MoneyValue(new BigDecimal("100.99"), SiteCurrency.MYR), profile,
                BigDecimal.valueOf(20_000), BigDecimal.valueOf(19_900), BigDecimal.valueOf(20_001))
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, balanceId, groupId, reservationIdempotencyId)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * getExcessMoney.execute(profileId) >> Optional.of(microBreachExcessMoney)
            0 * mcaDeactivationLogService.latestLogIsDeactivate(_)
            0 * createBalanceReservation.reserve(_, _, _, _, _, _)
            0 * asiaGatewayClient.getExcessMoneyAccount(_)
            0 * tasksService.addTask(_)
    }

    def anExcessMoneyAccount(MoneyValue excessMoney, Profile profile) {
        def limitProvider = new TestLimitProvider(new BigDecimal(5000), excessMoney.getCurrency(), new BigDecimal(5000), new BigDecimal(5000))
        def rule = ExcessMoneyRefundRule.builder()
            .profileCountry(Country.findByIso3Code(profile.getAddress().getCountryIso3Code()).orElse(Country.MY))
            .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
            .limitProvider(limitProvider)
            .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Singapore")))
            .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
            .build()

        new ExcessMoney(
            rule,
            excessMoney,
            excessMoney,
            profile
        )
    }

    def anExcessMoneyAccountWithRemediationTrigger(MoneyValue excessMoney, Profile profile,
                                                    BigDecimal limitAmount, BigDecimal targetBalance, BigDecimal remediationTrigger) {
        def limitProvider = new TestLimitProvider(limitAmount, excessMoney.getCurrency(), targetBalance, remediationTrigger)
        def rule = ExcessMoneyRefundRule.builder()
            .profileCountry(Country.findByIso3Code(profile.getAddress().getCountryIso3Code()).orElse(Country.MY))
            .profileTypes(ImmutableSet.of(ProfileType.PERSONAL))
            .limitProvider(limitProvider)
            .refundTime(ExcessMoneyRefundRule.RefundTime.refundAtEodAtTimezone(ZoneId.of("Asia/Kuala_Lumpur")))
            .mcaRestrictedNotificationTemplate(new SetExternalAccountToRestoreMca())
            .build()

        new ExcessMoney(
            rule,
            excessMoney,
            excessMoney,
            profile
        )
    }

}
