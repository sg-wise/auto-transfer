package com.transferwise.autotransfer.infrastructure.service.grouplimit

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.NotificationHandlerService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.infrastructure.service.common.RateService
import com.transferwise.autotransfer.model.grouplimit.GroupLimit
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.command.MovementCommand
import org.junit.jupiter.api.BeforeEach
import spock.lang.Specification
import spock.lang.Unroll

class MoveGroupExcessFundsSpec extends Specification {

    private GetGroupLimit getGroupLimit
    private BalanceClient balanceClient
    private RateService rateService
    private ProfileService profileService
    private NotificationHandlerService notificationHandlerService
    private INotificationServiceClient notificationServiceClient
    private MoveGroupExcessFunds moveGroupExcessFunds

    @BeforeEach
    void setup() {
        getGroupLimit = Mock(GetGroupLimit)
        balanceClient = Mock(BalanceClient)
        rateService = Mock(RateService)
        profileService = Mock(ProfileService)
        notificationHandlerService = Mock(NotificationHandlerService)
        notificationServiceClient = Mock(INotificationServiceClient)
        moveGroupExcessFunds = new MoveGroupExcessFunds(getGroupLimit, balanceClient, rateService, profileService, notificationHandlerService, notificationServiceClient)
    }

    def "should not move funds when no group limit found"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L

        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
            1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.empty()
            0 * balanceClient.moneyMovementForProfile(_, _, _)
            0 * notificationServiceClient.sendNotification(_)
    }

    def "should not move funds when there is no excess - money held is less than limit"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def groupLimit = new GroupLimit(new BigDecimal("100"), SiteCurrency.GBP, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, new BigDecimal("80"))

        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
            1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
            0 * balanceClient.moneyMovementForProfile(_, _, _)
            0 * notificationServiceClient.sendNotification(_)
    }

    def "should not move funds when there is no excess - money held equals limit"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def groupLimit = new GroupLimit(new BigDecimal("100"), SiteCurrency.GBP, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, new BigDecimal("100"))

        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
            1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
            0 * balanceClient.moneyMovementForProfile(_, _, _)
            0 * notificationServiceClient.sendNotification(_)
    }

    def "should move excess funds when money held exceeds limit"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def userId = 999L
            def limitAmount = new BigDecimal("1000")
            def limitCurrency = SiteCurrency.SGD
            def balanceCurrency = SiteCurrency.GBP
            def moneyHeld = new BigDecimal("1500")
            def currentBalanceAmount = BigDecimal.valueOf(50)
            def expectedMoveAmount = currentBalanceAmount // min(300, 50) = 50
            def groupLimit = new GroupLimit(limitAmount, limitCurrency, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, moneyHeld)
            def balance = BalanceHelper.makeBalanceValue(currentBalanceAmount, balanceCurrency, balanceId, groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, userId: userId, country: Country.AU])
            def notificationCommand = CreateMessageCommand.builder()
                .id("123")
                .notificationId("young-explorer-account-limit-reached")
                .profileId(profileId)
                .userId(userId)
                .build()

        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
            1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balance)
            1 * rateService.getRate(limitCurrency, balanceCurrency) >> new BigDecimal("0.6")
            1 * balanceClient.moneyMovementForProfile(profileId, _, { MovementCommand command ->
                command.amount.value == expectedMoveAmount &&
                command.amount.currency == balanceCurrency &&
                command.sourceBalanceId == balanceId
            })
            1 * profileService.getProfileById(profileId) >> profile
            1 * notificationHandlerService.buildNotificationCommandForMoveGroupExcessFunds(profileId, userId, expectedMoveAmount, balanceCurrency, limitAmount, limitCurrency) >> notificationCommand
            1 * notificationServiceClient.sendNotification(notificationCommand)
    }

    @Unroll
    def "should move excess funds when limit currency same as balance currency - #currency"() {
        given:
            def profileId = 123L
            def balanceId = 456L
            def groupId = 789L
            def userId = 999L
            def limitAmount = new BigDecimal("1000")
            def moneyHeld = new BigDecimal("1500")
            def currentBalanceAmount = BigDecimal.valueOf(600)
            def expectedMoveAmount = new BigDecimal("500") // min(500, 600) = 500
            def groupLimit = new GroupLimit(limitAmount, currency, "KID")
            def moneyHeldGroupLimit = new MoneyHeldGroupLimit(groupLimit, moneyHeld)
            def balance = BalanceHelper.makeBalanceValue(currentBalanceAmount, currency, balanceId, groupId)
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, userId: userId, country: Country.AU])
            def notificationCommand = CreateMessageCommand.builder()
                .id("123")
                .notificationId("young-explorer-account-limit-reached")
                .profileId(profileId)
                .userId(userId)
                .build()

        when:
            moveGroupExcessFunds.execute(profileId, balanceId, groupId)

        then:
            1 * getGroupLimit.execute(profileId, balanceId, groupId) >> Optional.of(moneyHeldGroupLimit)
            1 * balanceClient.getBalance(profileId, balanceId) >> Optional.of(balance)
            0 * rateService.getRate(_, _) // No conversion needed when currencies match
            1 * balanceClient.moneyMovementForProfile(profileId, _, { MovementCommand command ->
                command.amount.value == expectedMoveAmount &&
                command.amount.currency == currency &&
                command.sourceBalanceId == balanceId
            })
            1 * profileService.getProfileById(profileId) >> profile
            1 * notificationHandlerService.buildNotificationCommandForMoveGroupExcessFunds(profileId, userId, expectedMoveAmount, currency, limitAmount, currency) >> notificationCommand
            1 * notificationServiceClient.sendNotification(notificationCommand)

        where:
            currency << [SiteCurrency.SGD, SiteCurrency.AUD, SiteCurrency.NZD]
    }
}
