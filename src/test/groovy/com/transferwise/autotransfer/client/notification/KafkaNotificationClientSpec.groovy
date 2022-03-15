package com.transferwise.autotransfer.client.notification

import com.transferwise.autotransfer.client.helper.TestConstantsHelper
import com.transferwise.autotransfer.model.CreateMessageCommand
import com.transferwise.tasks.impl.tokafka.IToKafkaSenderService
import spock.lang.Specification

class KafkaNotificationClientSpec extends Specification {

	KafkaNotificationClient kafkaNotificationClient
	IToKafkaSenderService messageSender = Mock(IToKafkaSenderService)

	def setup() {
		kafkaNotificationClient = new KafkaNotificationClient(messageSender)
	}

	def "sendMessage sends with the correct fields"() {
		given:
			def command = CreateMessageCommand.builder().profileId(TestConstantsHelper.TEST_PROFILE_ID).userId(1L)
					.notificationId("some-notification-id").build()
		when:
			kafkaNotificationClient.sendNotification(command)
		then:
			1 * messageSender.sendMessage({
				it.topic == KafkaNotificationClient.CREATE_NOTIFICATION_MESSAGE_TOPIC
				it.key == command.getId()
				it.payload == command
			} as IToKafkaSenderService.SendMessageRequest)
	}
}
