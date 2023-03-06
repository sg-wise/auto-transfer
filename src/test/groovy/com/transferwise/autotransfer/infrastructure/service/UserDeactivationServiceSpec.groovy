package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.usersecurity.UserSecurityClient
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.security.v1.model.DeactivationReason
import spock.lang.Specification
import spock.lang.Unroll;

class UserDeactivationServiceSpec extends Specification {
    private userDeactivationService

    def setup() {
        userDeactivationService = new UserDeactivationService(Mock(INotificationServiceClient), Mock(UserSecurityClient), Mock(ISystemOptionService))
    }

    @Unroll
    def "deactivateAndNotify works as expected"() {
        given:
            def profile = new PersonalProfile(
                    id: profileId,
                    userId: 2L
            )
            def deactivationReason = DeactivationReason.SCAM
            def notificationId = UUID.randomUUID().toString()
            def command = CreateMessageCommand.builder().id("1231").notificationId(notificationId).build()

            userDeactivationService.systemOptionService.getStringValue(SystemOptions.ENABLE_NOTIFICATIONS_ON_DEACTIVATION_FOR_BALANCE_LIMIT, "") >> "4, 5"
        when:
            userDeactivationService.deactivateAndNotify(profile, deactivationReason, command)
        then:
            1 * userDeactivationService.userSecurityClient.addDeactivation(profile.getUserId(), deactivationReason)
            if (shouldSendNotification) {
                1 * userDeactivationService.notificationClient.sendNotification(command)
            } else {
                0 * userDeactivationService.notificationClient.sendNotification(_)
            }
        where:
            profileId | shouldSendNotification
            4         | true
            5         | true
            6         | false
    }
}
