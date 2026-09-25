package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.factory.AddressFactory
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.PersonalProfile
import com.wise.balance.interfaces.query.BalancesQuery
import com.wise.balance.interfaces.vo.BalanceTypeValue
import java.time.LocalDateTime
import org.awaitility.core.ConditionTimeoutException
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class ExcessMoneyCheckPipelineIntegrationTest extends BaseIntegrationSpec {

    def BALANCE_QUERY = BalancesQuery.builder().types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS)).build()

    def "Verify full pipeline for profile Updated event is not started for ineligible new country"() {
        given:
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def profileId = 1L
            def oldProfile = ProfileFactory.aProfileWithProperties([country: Country.MY, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            def newProfile = ProfileFactory.aProfileWithProperties([country: Country.US, createdAt: LocalDateTime.now(), updatedAt: LocalDateTime.now()])
            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(List.of("address.country"))
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(newProfile).when(profileClient).getProfileById(eq(profileId))
            doReturn(balanceValuesListResponse()).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        then: "Excess money check task not queued"
            thrown(ConditionTimeoutException)
    }

    def "Verify full pipeline for deposit event is not started for conditions"() {
        given:
            def depositEvent = EventFactory.aDepositEvent()
            def profileId = depositEvent.getProfileId()
        and:
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
            rateClient.addRate(SiteCurrency.GBP, SiteCurrency.SGD, 5)
            doReturn(profile).when(profileClient).getProfileById(eq(profileId))
            doReturn(balanceResponse).when(balanceClient).getProfileBalances(eq(profileId), eq(BALANCE_QUERY))
        when:
            wkpTestService.sendJsonMessage(KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC, depositEvent.stepId, depositEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.EXCESS_MONEY_CHECK.name(), null, 1)
        then: "Excess money check task not queued"
            thrown(ConditionTimeoutException)
        where:
            profile                        | balanceResponse
            aMalaysianProfile(125L)        | balanceValuesListResponse()
    }

    def balanceValuesListResponse() {
        [BalanceHelper.makeBalanceValue(BigDecimal.valueOf(25000), SiteCurrency.MYR, true, true)]
    }

    def aMalaysianProfile(profileId) {
        PersonalProfile.builder()
            .id(profileId)
            .userId(1L)
            .address(AddressFactory.aMalaysianAddress())
            .email("john.doe@example.com")
            .firstName("John")
            .lastName("Doe")
            .build()
    }

}
