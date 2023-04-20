package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.ProfileType
import com.transferwise.security.v1.model.DeactivationReason
import com.wise.balance.interfaces.response.AccountResponse
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.spy

class BalanceLimitServiceSpec extends Specification {
    private balanceLimitService

    def setup() {
        balanceLimitService = new BalanceLimitService(
            Mock(ProfileClient),
            Mock(BalanceClient),
            Mock(UserDeactivationService),
            Mock(MCADeactivationService),
            Mock(NotificationHandlerService),
            Mock(INotificationServiceClient),
            Mock(MCADeactivationLogService),
            Mock(ExcessMoneyConditionService)
        )
    }

    def "performBalanceLimitDeactivationWithUser works as expected"() {
        given:
            def profileId = 4
            def profile = new PersonalProfile(
                id: profileId,
                userId: 2L
            )
            def country = Country.SG
            def deactivationReason = DeactivationReason.SCAM

            def notificationId = UUID.randomUUID().toString()
            def command = CreateMessageCommand.builder().id("1231").notificationId(notificationId).build()
        when:
            balanceLimitService.performBalanceLimitDeactivationWithUser(profileId, deactivationReason, country)
        then:
            1 * balanceLimitService.profileClient.getProfileById(profileId) >> profile
            1 * balanceLimitService.userDeactivationService.deactivate(profileId, deactivationReason)
            1 * balanceLimitService.notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, country) >> command
            1 * balanceLimitService.notificationClient.sendNotification(command)
    }

    @Unroll
    def "mcaDeactivate deactivates when it's supposed to #profileCountry-#profileType-Balance ACTIVE-Logs ACTIVE/DEACTIVE"() {
        given:
            def profileId = 5
            def profile = new PersonalProfile(
                id: 5,
                userId: 3L,
                address: new Address(
                    "", "", profileCountry.countryISO2code(), "", "", ""
                ),
                type: profileType
            )

            def command = CreateMessageCommand.builder().id("1231").notificationId("balance-limit-account-restricted").build()
        and:
            1 * balanceLimitService.profileClient.getProfileById(profileId) >> profile
        and:
            AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(true).build()
            1 * balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
        when:
            balanceLimitService.mcaDeactivate(profileId)
        then:
            1 * balanceLimitService.mcaDeactivationService.deactivate(profileId)
            1 * balanceLimitService.mcaDeactivationLogService.log(profileId, DEACTIVATE)
            1 * balanceLimitService.notificationHandlerService.getBalanceLimitExceedAccountRestrictionCommand(profile) >> command
            1 * balanceLimitService.notificationClient.sendNotification(command)
        where:
            profileCountry | profileType
            Country.SG     | ProfileType.PERSONAL
            Country.MY     | ProfileType.PERSONAL
            Country.JP     | ProfileType.PERSONAL
            Country.JP     | ProfileType.BUSINESS
    }

    @Unroll
    def "mcaDeactivate does NOT deactivate when it's not supposed to #profileCountry-#profileType-Balance ACTIVE:#balanceActive-Logs ACTIVE/DEACTIVE"() {
        given:
            def profileId = 5
            def profile = new PersonalProfile(
                id: 5,
                userId: 3L,
                address: new Address(
                    "", "", profileCountry.countryISO2code(), "", "", ""
                ),
                type: profileType
            )
        and:
            if (!balanceActive) {
                AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(balanceActive).build()
                1 * balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
            } else {
                0 * balanceLimitService.balanceClient.getActiveAccount(_)
            }
        and:
            1 * balanceLimitService.profileClient.getProfileById(profileId) >> profile
        when:
            balanceLimitService.mcaDeactivate(profileId)
        then:
            0 * balanceLimitService.mcaDeactivationService.deactivate(profileId)
            0 * balanceLimitService.mcaDeactivationLogService.log(profileId, DEACTIVATE)
            0 * balanceLimitService.notificationHandlerService.getBalanceLimitExceedAccountRestrictionCommand(profile)
            0 * balanceLimitService.notificationClient.sendNotification(_)
        where:
            profileCountry | profileType          | balanceActive
            Country.SG     | ProfileType.PERSONAL | false
            Country.SG     | ProfileType.BUSINESS | true
            Country.MY     | ProfileType.BUSINESS | true
    }

    @Unroll
    def "mcaActivate calls correct functions when success/fail"() {
        given:
            def profileId = 5L
            def balanceLimitServiceSpy = spy(balanceLimitService)
        and:
            doReturn(shouldMcaActivate).when(balanceLimitServiceSpy).shouldMcaActivate(profileId)
        when:
            balanceLimitServiceSpy.mcaActivate(profileId)
        then:
            if (shouldMcaActivate) {
                1 * balanceLimitService.mcaDeactivationService.activate(profileId)
                1 * balanceLimitService.mcaDeactivationLogService.log(profileId, ACTIVATE)
            } else {
                0 * balanceLimitService.mcaDeactivationService.activate(profileId)
                0 * balanceLimitService.mcaDeactivationLogService.log(profileId, ACTIVATE)
            }
        where:
            shouldMcaActivate | _
            true              | _
            false             | _
    }

    @Unroll
    def "shouldMcaActivate works correctly"() {
        given:
            def profileId = testProfileId
            def profile = profileExists ? new PersonalProfile(
                id: profileId,
                userId: 3L,
                address: new Address(
                    "", "", profileCountry.countryISO2code(), "", "", ""
                ),
                type: profileType
            ) : null
        and:
            balanceLimitService.mcaDeactivationLogService.latestLogIsDeactivate(profileId) >> logIsDeactivated
        and:
            balanceLimitService.profileClient.getProfileById(profileId) >> profile
        and:
            if (accountResponseExists) {
                AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(accountResponseActive).build()
                balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
            } else {
                balanceLimitService.balanceClient.getActiveAccount(profileId) >> Optional.empty()
            }
        and:
            balanceLimitService.excessMoneyConditionService.hasExcessMoney(profileId) >> hasExcessMoney
        when:
            def check = balanceLimitService.shouldMcaActivate(profileId)
        then:
            assert check == expectedSuccess
        where:
            profileExists | testProfileId | profileCountry | profileType          | logIsDeactivated | accountResponseExists | accountResponseActive | hasExcessMoney | expectedSuccess
            true          | 5L            | Country.SG     | ProfileType.PERSONAL | true             | true                  | false                 | false          | true
            true          | 5L            | Country.MY     | ProfileType.PERSONAL | true             | true                  | false                 | false          | true
            true          | 5L            | Country.JP     | ProfileType.PERSONAL | true             | true                  | false                 | false          | true
            true          | 5L            | Country.JP     | ProfileType.BUSINESS | true             | true                  | false                 | false          | true
//			// Below are cases where we should not activate
//			// where there is a variation in at least one criteria from the success cases
            false         | 5L            | Country.SG     | ProfileType.PERSONAL | true             | true                  | false                 | false          | false
            false         | null          | Country.SG     | ProfileType.PERSONAL | true             | true                  | false                 | false          | false
            true          | 5L            | Country.SG     | ProfileType.BUSINESS | true             | true                  | false                 | false          | false
            true          | 5L            | Country.MY     | ProfileType.BUSINESS | true             | true                  | false                 | false          | false
            true          | 5L            | Country.SG     | ProfileType.PERSONAL | false            | true                  | false                 | false          | false
            true          | 5L            | Country.SG     | ProfileType.PERSONAL | true             | false                 | false                 | false          | false
            true          | 5L            | Country.SG     | ProfileType.PERSONAL | true             | true                  | true                  | false          | false
            true          | 5L            | Country.SG     | ProfileType.PERSONAL | true             | true                  | false                 | true           | false
    }
}
