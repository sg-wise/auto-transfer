package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.ProfileUpdatedEventHandlingConfiguration
import com.transferwise.autotransfer.tasks.handler.ReceiveOnlyProfileAddressCountryUpdatedHandler
import com.transferwise.autotransfer.tasks.processor.ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
import com.transferwise.common.domain.Country
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.ProfileUpdatedEvent
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class ReceiveOnlyProfileAddressCountryUpdatedTaskProcessorTest extends Specification {

	ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor processor

	ReceiveOnlyProfileAddressCountryUpdatedHandler handler = Mock()
    TaskConfigurationHelper taskConfigurationHelper = Mock()

    JsonConverter jsonConverter = DefaultJsonConverter.instance()

	def setup() {
		processor = new ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor(handler, taskConfigurationHelper)
	}

	def "isTransactional is false"() {
		expect:
			!processor.isTransactional(null)
	}

	def "process results in DONE when event is handled without error"() {
		given:
			def event = aProfileUpdatedEvent()
		when:
			def result = processor.process(aTask(jsonConverter.fromObject(event)))
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
			1 * handler.handle(event, _)
            1 * taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(_) >> false
	}

	def "process results in COMMIT AND RETRY when event is handled with error"() {
		given:
			def event = aProfileUpdatedEvent()
		when:
			def result = processor.process(aTask(jsonConverter.fromObject(event)))
		then:
			result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
			1 * handler.handle(event, _) >> { throw new IllegalArgumentException() }
            1 * taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(_) >> false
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

	static aTask(String data) {
		new Task(type: TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name(), data: data)
	}
}
