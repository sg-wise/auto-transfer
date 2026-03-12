package com.transferwise.autotransfer.integration.jpyladunusedfundstracking

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import spock.lang.Unroll

import org.mockito.ArgumentCaptor

import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.verify

class JpyLadUnusedFundsReminderServiceIntegrationTest extends BaseIntegrationSpec {

    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def cleanup() {
        jpyLadUnusedFundsTrackingRepository.deleteAll()
    }

    @Unroll
    def "should send notification with correct payload for #country profile"() {
        given: "a profile in specific country with open tracking"
            def profileId = 200L + offset
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
            jpyLadUnusedFundsTrackingRecordService.startTracking(profileId)
        and: "mocks are set up"
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(List.of(BalanceHelper.makeBalanceValue(amount, currency)))
                .when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
            rateClient.addRate(currency, currency, 1.0)

        when: "reminder service is executed"
            jpyLadUnusedFundsReminderService.execute(profileId)

        then: "notification is sent with correct payload"
            ArgumentCaptor<CreateMessageCommand> commandCaptor = ArgumentCaptor.forClass(CreateMessageCommand)
            verify(notificationServiceClient).sendNotification(commandCaptor.capture())
            def capturedCommand = commandCaptor.getValue()
            capturedCommand.notificationId == "jpy-high-balance-reminder"
            capturedCommand.profileId == profileId
            capturedCommand.userId == profile.userId
            capturedCommand.payload.amount == amount
            capturedCommand.payload.currency == currency.getCode()
        and: "state is updated"
            def tracking = jpyLadUnusedFundsTrackingRepository.findOpenTrackingByProfileId(profileId)
            tracking[0].state == JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT

        where:
            country     | currency           | amount                      | offset
            Country.JP  | SiteCurrency.JPY   | BigDecimal.valueOf(500000)  | 0
            Country.SG  | SiteCurrency.SGD   | BigDecimal.valueOf(5000)    | 1
            Country.MY  | SiteCurrency.MYR   | BigDecimal.valueOf(20000)   | 2
            Country.GB  | SiteCurrency.GBP   | BigDecimal.valueOf(3000)    | 3
    }

    def "should progress through all reminder states correctly"() {
        given: "a profile with open tracking"
            def profileId = 210L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.JP])
            jpyLadUnusedFundsTrackingRecordService.startTracking(profileId)
        and: "mocks are set up"
            doReturn(profile).when(profileClient).getProfileById(profileId)
            doReturn(List.of(BalanceHelper.makeBalanceValue(BigDecimal.valueOf(500000), SiteCurrency.JPY)))
                .when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
            rateClient.addRate(SiteCurrency.JPY, SiteCurrency.JPY, 1.0)

        when: "first reminder is sent"
            jpyLadUnusedFundsReminderService.execute(profileId)
        then: "state is FIRST_REMINDER_SENT"
            def tracking1 = jpyLadUnusedFundsTrackingRepository.findOpenTrackingByProfileId(profileId)
            tracking1[0].state == JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT

        when: "second reminder is sent"
            jpyLadUnusedFundsReminderService.execute(profileId)
        then: "state is SECOND_REMINDER_SENT"
            def tracking2 = jpyLadUnusedFundsTrackingRepository.findOpenTrackingByProfileId(profileId)
            tracking2[0].state == JpyLadUnusedFundsTrackingState.SECOND_REMINDER_SENT

        when: "third reminder is sent"
            jpyLadUnusedFundsReminderService.execute(profileId)
        then: "tracking is closed"
            def openTrackings = jpyLadUnusedFundsTrackingRepository.findOpenTrackingByProfileId(profileId)
            openTrackings.isEmpty()
        and: "state is TRACKING_STOPPED_MAX_REMINDERS"
            def allTrackings = transactionsHelper.withTransaction().asNew().call({
                jpyLadUnusedFundsTrackingRepository.findAll().toList()
            })
            def closedTracking = allTrackings.find { it.profileId == profileId }
            closedTracking.state == JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_MAX_REMINDERS
            closedTracking.closedAt != null
    }

    def "should throw exception when no open tracking exists"() {
        given: "a profile without open tracking"
            def profileId = 220L

        when: "reminder service is executed"
            jpyLadUnusedFundsReminderService.execute(profileId)

        then: "IllegalStateException is thrown"
            def exception = thrown(IllegalStateException)
            exception.message == "No open tracking found for profile: 220"
    }
}
