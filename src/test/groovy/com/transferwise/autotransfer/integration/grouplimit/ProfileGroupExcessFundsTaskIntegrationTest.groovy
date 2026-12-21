package com.transferwise.autotransfer.integration.grouplimit

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.grouplimit.ProfileGroupExcessFundCommand
import com.transferwise.autotransfer.tasks.KafkaTopics
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.when

class ProfileGroupExcessFundsTaskIntegrationTest extends BaseIntegrationSpec {
    // This test checks whether the PROFILE_GROUP_EXCESS_FUND task is scheduled correctly when relevant events are processed.

    def cleanup() {
        testTaskHelper.resetTasks()
        wkpTestService.clear()
    }

    @Unroll
    def "Verify PROFILE_GROUP_EXCESS_FUND task queued for qualifying ProfileUpdatedEvent for #country with #numMcas MCAs exceeding limit"() {
        given: "profile updated event with address change"
            def profileId = 123L
            def groupIds = numMcas == 1 ? [789L] : [789L, 790L]
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.US])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])

            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(["address.country"])
        and: "profile country has group limit configured"
            doReturn(newProfile).when(profileClient).getProfileById(profileId)
        and: "MCAs exist and have excess funds"
            def mcas = groupIds.collect { groupId ->
                BalanceHelper.makeMultiCurrencyAccount(
                    groupId,
                    "KID",
                    BigDecimal.valueOf(2500), // Exceeds limit
                    currency
                )
            }
            def mcaResponse = BalanceHelper.makeMultiCurrencyAccountsResponse(mcas)
            when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))
        and: "rate setup"
            rateClient.addRate(currency, currency, 1.0)
        when: "profile updated event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
        then: "PROFILE_GROUP_EXCESS_FUND task is scheduled"
            def profileGroupExcessFundTask = testTaskHelper.waitForTaskToBeEnqueued(TaskType.PROFILE_GROUP_EXCESS_FUND.name(), null, 1)
        and: "verify task data"
            noExceptionThrown()
            profileGroupExcessFundTask
            def command = jsonConverter.toObject(profileGroupExcessFundTask[0].getData(), ProfileGroupExcessFundCommand.class)
            command.profileId() == profileId
        where:
            country    | currency         | numMcas
            Country.AU | SiteCurrency.AUD | 1
            Country.NZ | SiteCurrency.NZD | 1
            Country.SG | SiteCurrency.SGD | 1
            Country.AU | SiteCurrency.AUD | 2
            Country.SG | SiteCurrency.SGD | 2
    }

    @Unroll
    def "Verify PROFILE_GROUP_EXCESS_FUND task not queued for unqualified ProfileUpdatedEvent when #scenario"() {
        given: "profile updated event"
            def profileId = 124L
            def profileUpdatedEvent = EventFactory.aProfileUpdatedEvent()
            def oldProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: oldCountry])
            def newProfile = ProfileFactory.aProfileWithProperties([id: profileId, country: newCountry])

            profileUpdatedEvent.setOldProfile(oldProfile)
            profileUpdatedEvent.setNewProfile(newProfile)
            profileUpdatedEvent.setUpdatedPropertyNames(updatedProperties)
        and: "profile setup"
            doReturn(newProfile).when(profileClient).getProfileById(profileId)
        and: "MCA setup"
            if (mcaResponse != null) {
                when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))
            } else {
                when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.empty())
            }
        and: "rate setup"
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            rateClient.addRate(SiteCurrency.NZD, SiteCurrency.NZD, 1.0)
            rateClient.addRate(SiteCurrency.SGD, SiteCurrency.SGD, 1.0)
        when: "profile updated event is processed"
            wkpTestService.sendJsonMessage(KafkaTopics.PROFILE_UPDATED, profileUpdatedEvent.newProfile.id, profileUpdatedEvent)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.PROFILE_GROUP_EXCESS_FUND.name(), null, 1)
        then: "PROFILE_GROUP_EXCESS_FUND task is not scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                              | oldCountry | newCountry | updatedProperties   | mcaResponse
            "profile country has no group limit"  | Country.SG | Country.US | ["address.country"] | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccount(789L, "KID", BigDecimal.valueOf(1500), SiteCurrency.USD)])
            "profile has no MCA"                  | Country.US | Country.AU | ["address.country"] | BalanceHelper.makeMultiCurrencyAccountsResponse([])
            "funds below limit"                   | Country.US | Country.AU | ["address.country"] | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccount(789L, "KID", BigDecimal.valueOf(500), SiteCurrency.AUD)])
            "funds equal limit"                   | Country.US | Country.AU | ["address.country"] | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccount(789L, "KID", BigDecimal.valueOf(2000), SiteCurrency.AUD)])
            "account type not in limit config"    | Country.US | Country.AU | ["address.country"] | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccount(789L, "PERSONAL", BigDecimal.valueOf(2500), SiteCurrency.AUD)])
            "non-address property updated"        | Country.AU | Country.AU | ["phone"]           | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccount(789L, "KID", BigDecimal.valueOf(2500), SiteCurrency.AUD)])
    }
}
