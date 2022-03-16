package com.transferwise.autotransfer.client.notification

import com.transferwise.autotransfer.client.helper.TestConstantsHelper
import com.transferwise.autotransfer.model.notification.CreateMessageCommand
import com.transferwise.autotransfer.service.messaging.IKafkaHelper
import spock.lang.Specification

class KafkaNotificationClientSpec extends Specification {

	KafkaNotificationClient kafkaNotificationClient
	IKafkaHelper kafkaHelper = Mock(IKafkaHelper)

	def setup() {
		kafkaNotificationClient = new KafkaNotificationClient(kafkaHelper)
	}

	def "sendMessage sends with the correct fields"() {
		given:
			def command = CreateMessageCommand.builder().profileId(TestConstantsHelper.TEST_PROFILE_ID).userId(1L)
					.notificationId("some-notification-id").build()
		when:
			kafkaNotificationClient.sendNotification(command)
		then:
			1 * kafkaHelper.sendTransactionalJsonMessage(
				KafkaNotificationClient.CREATE_NOTIFICATION_MESSAGE_TOPIC,
					command,
					command.getId()
			)
	}
}
