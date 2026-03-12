package com.transferwise.autotransfer.infrastructure.service.jpyladunusedfundstracking

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.infrastructure.service.common.BalanceService
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTracking
import com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking.JpyLadUnusedFundsTrackingState
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.ProfileType
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification
import spock.lang.Unroll

class JpyLadUnusedFundsReminderServiceTest extends Specification {

    JpyLadUnusedFundsTrackingRecordService trackingRecordService = Mock()
    INotificationServiceClient notificationServiceClient = Mock()
    ProfileService profileService = Mock()
    BalanceService balanceService = Mock()

    JpyLadUnusedFundsReminderService service = new JpyLadUnusedFundsReminderService(
        trackingRecordService,
        notificationServiceClient,
        profileService,
        balanceService
    )

    @Unroll
    def "should send reminder and update state from #currentState"() {
        given: "a profile with open tracking in current state"
            def profileId = 123L
            def userId = 456L
            def tracking = JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(currentState)
                .build()
            def profile = new PersonalProfile(
                id: profileId,
                userId: userId,
                address: new Address(1L, "", "", Country.JP.countryISO2code(), Country.JP.countryISO3code(), "", ""),
                type: ProfileType.PERSONAL
            )
            def balance = new MoneyValue(BigDecimal.valueOf(500000), SiteCurrency.JPY)

        when: "execute is called"
            service.execute(profileId)

        then: "tracking is fetched"
            1 * trackingRecordService.getOpenTrackingForProfileId(profileId) >> Optional.of(tracking)
        and: "profile and balance are fetched"
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceService.getTotalBalanceValue(profileId, SiteCurrency.JPY) >> Optional.of(balance)
        and: "notification is sent"
            1 * notificationServiceClient.sendNotification(_)
        and: "state is updated correctly"
            1 * trackingRecordService."${expectedMethod}"(profileId)

        where:
            currentState                                             | expectedMethod
            JpyLadUnusedFundsTrackingState.TRACKING_STARTED          | "markFirstReminderSent"
            JpyLadUnusedFundsTrackingState.FIRST_REMINDER_SENT       | "markSecondReminderSent"
            JpyLadUnusedFundsTrackingState.SECOND_REMINDER_SENT      | "closeTrackingMaxRemindersReached"
    }

    @Unroll
    def "should use profile currency #currency for #country profile"() {
        given: "a profile with address in specific country"
            def profileId = 123L
            def tracking = JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(JpyLadUnusedFundsTrackingState.TRACKING_STARTED)
                .build()
            def profile = new PersonalProfile(
                id: profileId,
                userId: 456L,
                address: new Address(1L, "", "", country.countryISO2code(), country.countryISO3code(), "", ""),
                type: ProfileType.PERSONAL
            )
            def balance = new MoneyValue(BigDecimal.valueOf(10000), currency)

        when: "execute is called"
            service.execute(profileId)

        then: "tracking is fetched"
            1 * trackingRecordService.getOpenTrackingForProfileId(profileId) >> Optional.of(tracking)
        and: "profile is fetched"
            1 * profileService.getProfileById(profileId) >> profile
        and: "balance is fetched with correct currency"
            1 * balanceService.getTotalBalanceValue(profileId, currency) >> Optional.of(balance)
        and: "notification payload contains correct currency"
            1 * notificationServiceClient.sendNotification({ CreateMessageCommand cmd ->
                cmd.payload.currency == currency.getCode()
            })
        and: "state is updated"
            1 * trackingRecordService.markFirstReminderSent(profileId)

        where:
            country     | currency
            Country.JP  | SiteCurrency.JPY
            Country.SG  | SiteCurrency.SGD
            Country.MY  | SiteCurrency.MYR
            Country.GB  | SiteCurrency.GBP
    }

    def "should use zero balance when balance service returns empty"() {
        given: "a profile with no balance"
            def profileId = 123L
            def tracking = JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(JpyLadUnusedFundsTrackingState.TRACKING_STARTED)
                .build()
            def profile = new PersonalProfile(
                id: profileId,
                userId: 456L,
                address: new Address(1L, "", "", Country.JP.countryISO2code(), Country.JP.countryISO3code(), "", ""),
                type: ProfileType.PERSONAL
            )

        when: "execute is called"
            service.execute(profileId)

        then: "tracking is fetched"
            1 * trackingRecordService.getOpenTrackingForProfileId(profileId) >> Optional.of(tracking)
        and: "profile is fetched"
            1 * profileService.getProfileById(profileId) >> profile
        and: "balance service returns empty"
            1 * balanceService.getTotalBalanceValue(profileId, SiteCurrency.JPY) >> Optional.empty()
        and: "notification is sent with zero balance"
            1 * notificationServiceClient.sendNotification({ CreateMessageCommand cmd ->
                cmd.payload.amount == BigDecimal.ZERO &&
                cmd.payload.currency == "JPY"
            })
        and: "state is updated"
            1 * trackingRecordService.markFirstReminderSent(profileId)
    }

    def "should throw IllegalStateException when no open tracking found"() {
        given: "a profile with no open tracking"
            def profileId = 123L

        when: "execute is called"
            service.execute(profileId)

        then: "tracking service is called"
            1 * trackingRecordService.getOpenTrackingForProfileId(profileId) >> Optional.empty()
        and: "IllegalStateException is thrown"
            def exception = thrown(IllegalStateException)
            exception.message == "No open tracking found for profile: 123"
    }

    def "should throw IllegalStateException for unexpected tracking state"() {
        given: "a profile with tracking in closed state"
            def profileId = 123L
            def tracking = JpyLadUnusedFundsTracking.builder()
                .profileId(profileId)
                .state(JpyLadUnusedFundsTrackingState.TRACKING_STOPPED_FUNDS_USED)
                .build()
            def profile = new PersonalProfile(
                id: profileId,
                userId: 456L,
                address: new Address(1L, "", "", Country.JP.countryISO2code(), Country.JP.countryISO3code(), "", ""),
                type: ProfileType.PERSONAL
            )
            def balance = new MoneyValue(BigDecimal.valueOf(500000), SiteCurrency.JPY)

        when: "execute is called"
            service.execute(profileId)

        then: "tracking is fetched"
            1 * trackingRecordService.getOpenTrackingForProfileId(profileId) >> Optional.of(tracking)
        and: "profile and balance are fetched"
            1 * profileService.getProfileById(profileId) >> profile
            1 * balanceService.getTotalBalanceValue(profileId, SiteCurrency.JPY) >> Optional.of(balance)
        and: "notification is sent"
            1 * notificationServiceClient.sendNotification(_)
        and: "IllegalStateException is thrown when updating state"
            def exception = thrown(IllegalStateException)
            exception.message == "Unexpected state for sending reminder: TRACKING_STOPPED_FUNDS_USED"
    }
}
