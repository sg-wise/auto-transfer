package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.notification.INotificationServiceClient
import com.transferwise.autotransfer.client.profile.ProfileClient
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile
import com.transferwise.security.v1.model.DeactivationReason
import com.transferwise.common.domain.Country
import spock.lang.Specification

class BalanceLimitExceedDeactivationServiceSpec extends Specification {
	private balanceLimitExceedDeactivationService

	def setup() {
		balanceLimitExceedDeactivationService = new BalanceLimitExceedDeactivationService(
				Mock(ProfileClient),
				Mock(UserDeactivationService),
				Mock(MCADeactivationService),
				Mock(NotificationHandlerService),
				Mock(INotificationServiceClient)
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

	def "performBalanceLimitDeactivationWithMCA works as expected"() {
		given:
			def profileId = 5
			def country = Country.SG
			def profile = new PersonalProfile(
					id: 5,
					userId: 3L,
					address: new Address(
							"", "", country.countryISO2code(), "", "", ""
					)
			)

			def notificationId = UUID.randomUUID().toString()
			def command = CreateMessageCommand.builder().id("1231").notificationId(notificationId).build()
		when:
			balanceLimitExceedDeactivationService.performBalanceLimitDeactivationWithMCA(profileId)
		then:
			1 * balanceLimitExceedDeactivationService.profileClient.getProfileById(profileId) >> profile
			1 * balanceLimitExceedDeactivationService.mcaDeactivationService.deactivate(profileId)
			1 * balanceLimitExceedDeactivationService.notificationHandlerService.getBalanceLimitExceedDeactivationCommand(profile, country) >> command
			1 * balanceLimitExceedDeactivationService.notificationClient.sendNotification(command)
	}
}
