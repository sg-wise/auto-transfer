package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.ProfileUpdatedEventHandlingConfiguration
import com.transferwise.autotransfer.tasks.handler.ReceiveOnlyProfileAddressCountryUpdatedHandler
import com.transferwise.autotransfer.tasks.processor.ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor
import com.transferwise.common.domain.Country
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.ProfileUpdatedEvent
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class ReceiveOnlyProfileAddressCountryUpdatedTaskProcessorTest extends Specification {

	ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor processor

	JsonConverter jsonConverter = Mock()
	ReceiveOnlyProfileAddressCountryUpdatedHandler handler = Mock()

	def setup() {
		processor = new ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor(jsonConverter, handler)
	}

	def "isTransactional is false"() {
		expect:
			!processor.isTransactional(null)
	}

	def "process results in DONE when event is handled without error"() {
		given:
			def event = aProfileUpdatedEvent()
		when:
			def result = processor.process(aTask())
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
			1 * jsonConverter.toObject(_, ProfileUpdatedEvent.class) >> event
			1 * handler.handle(event, _)
	}

	def "process results in COMMIT AND RETRY when event is handled with error"() {
		given:
			def event = aProfileUpdatedEvent()
		when:
			def result = processor.process(aTask())
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
			1 * jsonConverter.toObject(_, ProfileUpdatedEvent.class) >> event
			1 * handler.handle(event, _) >> { throw new IllegalArgumentException() }
	}

	static aProfileUpdatedEvent() {
		ProfileUpdatedEvent.builder()
				.oldProfile(BusinessProfile.builder()
						.id(123L)
						.address(Address.builder()
								.countryIso2Code(Country.US.countryISO2code())
								.build())
						.build())
				.newProfile(BusinessProfile.builder()
						.id(123L)
						.address(Address.builder()
								.countryIso2Code(Country.IN.countryISO2code())
								.build())
						.build())
				.updatedPropertyNames(List.of(ProfileUpdatedEventHandlingConfiguration.ADDRESS_COUNTRY_PROPERTY_NAME))
				.build()
	}

	static aTask() {
		new Task(type: TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name())
	}
}
