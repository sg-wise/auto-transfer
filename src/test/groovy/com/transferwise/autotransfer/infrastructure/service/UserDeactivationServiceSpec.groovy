package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.usersecurity.UserSecurityClient
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.security.v1.model.DeactivationReason
import spock.lang.Specification
import spock.lang.Unroll;

class UserDeactivationServiceSpec extends Specification {
    private userDeactivationService

    def setup() {
        userDeactivationService = new UserDeactivationService(Mock(INotificationServiceClient), Mock(UserSecurityClient))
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
        when:
            userDeactivationService.deactivateAndNotify(profile, deactivationReason, command)
        then:
            1 * userDeactivationService.userSecurityClient.addDeactivation(profile.getUserId(), deactivationReason)
            1 * userDeactivationService.notificationClient.sendNotification(command)
        where:
            profileId | shouldSendNotification
            4         | true
    }
}
