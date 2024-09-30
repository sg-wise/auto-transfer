package com.transferwise.autotransfer.receiveonly.tasks

import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.integration.common.TestIdSequenceProvider
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.config.ProfileUpdatedEventHandlingConfiguration
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.ProfileUpdatedEvent
import org.awaitility.core.ConditionTimeoutException

import java.time.LocalDateTime

import static org.mockito.ArgumentMatchers.anyBoolean
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class ReceiveOnlyProfileAddressCountryUpdatedHandlerIntegrationTest extends BaseIntegrationSpec {

	def setup() {
		testTaskHelper.resetTasks()
	}

	def "ProfileUpdatedEvent creates PROFILE_UPDATED task when address country is updated & profile has receive only eligibility"() {
		given:
			def profileId = TestIdSequenceProvider.nextId
			def event = ProfileUpdatedEvent.builder()
					.oldProfile(BusinessProfile.builder()
							.id(profileId)
							.address(Address.builder()
									.countryIso2Code(Country.US.countryISO2code())
									.build())
							.build())
					.newProfile(BusinessProfile.builder()
							.id(profileId)
							.address(Address.builder()
									.countryIso2Code(Country.IN.countryISO2code())
									.build())
                            .updatedAt(LocalDateTime.now())
							.build())
					.updatedPropertyNames(List.of(ProfileUpdatedEventHandlingConfiguration.ADDRESS_COUNTRY_PROPERTY_NAME))
					.build()
		and:
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
			doReturn(true).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
			doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
		and: "wkp migration is enabled"
            doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.MIGRATE_TOPIC_TO_WKP_ENABLED), anyBoolean())
        when: "On ProfileUpdatedEvent"
			wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, event.newProfile.id, event)
		then: "PROFILE_UPDATED task completes successfully"
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name(), null, 10)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
            testTaskHelper.waitForTaskToFinish(TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name(), WkpTwTaskParams.WKP_SUB_TYPE, 10)
	}

	def "ProfileUpdatedEvent does not create PROFILE_UPDATED task when address country is not updated or profile does not have receive only eligibility"() {
		given:
			def profileId = TestIdSequenceProvider.nextId
			def event = ProfileUpdatedEvent.builder()
					.oldProfile(BusinessProfile.builder()
							.id(profileId)
							.address(Address.builder()
									.countryIso2Code(Country.US.countryISO2code())
									.build())
							.build())
					.newProfile(BusinessProfile.builder()
							.id(profileId)
							.address(Address.builder()
									.countryIso2Code(Country.IN.countryISO2code())
									.build())
							.build())
					.build()
		and:
			doReturn(true).when(systemOptionServiceSpy).getBooleanValue(eq(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK), anyBoolean())
			doReturn(false).when(balanceClient).isProfileReceiveOnlyEligible(eq(profileId))
			doReturn(Optional.of(TestFixtures.aBorderlessAccountResponse(SiteCurrency.USD))).when(balanceClient).getActiveAccount(eq(profileId))
		when: "On ProfileUpdatedEvent"
			wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, event.newProfile.id, event)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name(), null, 2)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name(), WkpTwTaskParams.WKP_SUB_TYPE, 2)
		then: "PROFILE_UPDATED task not created"
			thrown(ConditionTimeoutException.class)
	}
}
