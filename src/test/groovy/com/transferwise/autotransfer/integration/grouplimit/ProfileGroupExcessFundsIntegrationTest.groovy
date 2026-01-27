package com.transferwise.autotransfer.integration.grouplimit

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.BalanceHelper
import com.transferwise.common.domain.Country
import com.transferwise.fx.payment.SiteCurrency
import org.awaitility.core.ConditionTimeoutException
import spock.lang.Unroll

import static org.mockito.Mockito.when

class ProfileGroupExcessFundsIntegrationTest extends BaseIntegrationSpec {

    def "should schedule tasks when two applicable limits exist"() {
        given:
            def profileId = 123L
            def groupId1 = 789L
            def groupId2 = 790L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])
            def mca1 = BalanceHelper.makeMultiCurrencyAccount(
                groupId1,
                "KID",
                BigDecimal.valueOf(1500),
                SiteCurrency.AUD
            )
            def mca2 = BalanceHelper.makeMultiCurrencyAccount(
                groupId2,
                "KID",
                BigDecimal.valueOf(1200),
                SiteCurrency.AUD
            )
            def mcaResponse = BalanceHelper.makeMultiCurrencyAccountsResponse([mca1, mca2])
        and:
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId1)).thenReturn(Optional.of(mca1))
        when:
            profileGroupExcessFunds.execute(profileId)

        then:
            def moveGroupExcessFundTasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null)

            moveGroupExcessFundTasks.size() == 2

            def taskData1 = jsonConverter.toObject(moveGroupExcessFundTasks[0].getData(), MoveGroupExcessFundCommand.class)
            def taskData2 = jsonConverter.toObject(moveGroupExcessFundTasks[1].getData(), MoveGroupExcessFundCommand.class)

            taskData1.profileId() == profileId
            taskData1.balanceId() == null
            taskData1.groupId() in [groupId1, groupId2]

            taskData2.profileId() == profileId
            taskData2.balanceId() == null
            taskData2.groupId() in [groupId1, groupId2]

            taskData1.groupId() != taskData2.groupId()
    }

    @Unroll
    def "should not schedule task when #scenario"() {
        given:
            def profileId = 123L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
        and:
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            if (mcaResponse != null) {
                when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))
            } else {
                when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.empty())
            }

        when:
            profileGroupExcessFunds.execute(profileId)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)

        then: "moveGroupExcessFundTask is not scheduled"
            thrown(ConditionTimeoutException)

        where:
            scenario                            | country    | mcaResponse
            "no applicable limits exist"        | Country.US | null
            "profile has no MCA"                | Country.SG | BalanceHelper.makeMultiCurrencyAccountsResponse([])
            "profile has no MCA of correct type"| Country.AU | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccount(789L, "TEAM", BigDecimal.valueOf(1500), SiteCurrency.AUD)])
    }
}
