package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.client.balance.BalanceClient
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.persistence.model.MCADeactivationLog
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.profile.interfaces.ProfileType
import com.transferwise.security.v1.model.DeactivationReason
import com.transferwise.common.domain.Country
import com.wise.balance.interfaces.response.AccountResponse
import spock.lang.Specification
import spock.lang.Unroll

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE
import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE

class BalanceLimitExceedDeactivationServiceSpec extends Specification {
    private balanceLimitExceedDeactivationService

    def setup() {
        balanceLimitExceedDeactivationService = new BalanceLimitExceedDeactivationService(
            Mock(ProfileClient),
            Mock(BalanceClient),
            Mock(UserDeactivationService),
            Mock(MCADeactivationService),
            Mock(NotificationHandlerService),
            Mock(INotificationServiceClient),
            Mock(MCADeactivationLogService)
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
            balanceLimitExceedDeactivationService.performBalanceLimitDeactivationWithUser(profileId, deactivationReason, country)
        then:
            1 * balanceLimitExceedDeactivationService.profileClient.getProfileById(profileId) >> profile
            1 * balanceLimitExceedDeactivationService.userDeactivationService.deactivate(profileId, deactivationReason)
            1 * balanceLimitExceedDeactivationService.notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, country) >> command
            1 * balanceLimitExceedDeactivationService.notificationClient.sendNotification(command)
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

            def notificationId = UUID.randomUUID().toString()
            def command = CreateMessageCommand.builder().id("1231").notificationId(notificationId).build()
        and:
            AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(true).build()
            1 * balanceLimitExceedDeactivationService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
        and:
            1 * balanceLimitExceedDeactivationService.profileClient.getProfileById(profileId) >> profile
        when:
            balanceLimitExceedDeactivationService.mcaDeactivate(profileId)
        then:
            1 * balanceLimitExceedDeactivationService.mcaDeactivationService.deactivate(profileId)
            1 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.log(profileId, DEACTIVATE)
            1 * balanceLimitExceedDeactivationService.notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, profileCountry) >> command
            1 * balanceLimitExceedDeactivationService.notificationClient.sendNotification(command)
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

            def notificationId = UUID.randomUUID().toString()
            def command = CreateMessageCommand.builder().id("1231").notificationId(notificationId).build()
        and:
            AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(balanceActive).build()
            1 * balanceLimitExceedDeactivationService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
        and:
            1 * balanceLimitExceedDeactivationService.profileClient.getProfileById(profileId) >> profile
        when:
            balanceLimitExceedDeactivationService.mcaDeactivate(profileId)
        then:
            0 * balanceLimitExceedDeactivationService.mcaDeactivationService.deactivate(profileId)
            0 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.log(profileId, DEACTIVATE)
            0 * balanceLimitExceedDeactivationService.notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, profileCountry) >> command
            0 * balanceLimitExceedDeactivationService.notificationClient.sendNotification(command)
        where:
            profileCountry | profileType          | balanceActive
            Country.SG     | ProfileType.PERSONAL | false
            Country.SG     | ProfileType.BUSINESS | true
            Country.MY     | ProfileType.BUSINESS | true
    }

    def "mcaActivate activates when it's supposed to #profileCountry-#profileType-Balance DEACTIVE-Logs DEACTIVE"() {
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
            AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(false).build()
            1 * balanceLimitExceedDeactivationService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
        and:
            1 * balanceLimitExceedDeactivationService.profileClient.getProfileById(profileId) >> profile
        and:
            MCADeactivationLog log = MCADeactivationLog.builder().profileId(profileId).activationStatus(DEACTIVATE.name()).build()
            1 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.getLatestLog(profileId) >> Optional.of(log)
        when:
            balanceLimitExceedDeactivationService.mcaActivate(profileId)
        then:
            1 * balanceLimitExceedDeactivationService.mcaDeactivationService.activate(profileId)
            1 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.log(profileId, ACTIVATE)
        where:
            profileCountry | profileType
            Country.SG     | ProfileType.PERSONAL
            Country.MY     | ProfileType.PERSONAL
            Country.JP     | ProfileType.PERSONAL
            Country.JP     | ProfileType.BUSINESS
    }

    def "mcaActivate does not activate when it's not supposed to #profileCountry-#profileType-Balance DEACTIVE-Logs #logsActive"() {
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
            AccountResponse accountResponse = AccountResponse.builder().profileId(profileId).active(balanceActive).build()
            1 * balanceLimitExceedDeactivationService.balanceClient.getActiveAccount(profileId) >> Optional.of(accountResponse)
        and:
            1 * balanceLimitExceedDeactivationService.profileClient.getProfileById(profileId) >> profile
        and:
            if (logsPresent) {
                MCADeactivationLog log = MCADeactivationLog.builder().profileId(profileId).activationStatus(logsActive.name()).build()
                if (balanceActive) {
                    0 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.getLatestLog(profileId) >> Optional.of(log)
                } else {
                    1 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.getLatestLog(profileId) >> Optional.of(log)
                }
            } else {
                // Semantically, this means that the balance is active from Auto-transfer point of view since there's no logs
                1 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.getLatestLog(profileId) >> Optional.empty()
            }
        when:
            balanceLimitExceedDeactivationService.mcaActivate(profileId)
        then:
            0 * balanceLimitExceedDeactivationService.mcaDeactivationService.activate(profileId)
            0 * balanceLimitExceedDeactivationService.mcaDeactivationLogService.log(profileId, ACTIVATE)
        where:
            profileCountry | profileType          | balanceActive | logsActive | logsPresent
            Country.SG     | ProfileType.BUSINESS | false         | DEACTIVATE | true
            Country.MY     | ProfileType.BUSINESS | false         | DEACTIVATE | true
            Country.SG     | ProfileType.PERSONAL | true          | DEACTIVATE | true
            Country.SG     | ProfileType.PERSONAL | true          | ACTIVATE   | true
            Country.SG     | ProfileType.PERSONAL | false         | ACTIVATE   | true
            Country.SG     | ProfileType.PERSONAL | false         | null       | false

    }

}
