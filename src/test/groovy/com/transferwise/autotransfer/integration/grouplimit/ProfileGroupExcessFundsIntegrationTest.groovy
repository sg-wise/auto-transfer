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
            def balanceId1 = 101L
            def balanceId2 = 102L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: Country.AU])

            def balance1 = BalanceHelper.makeBalance(balanceId1, SiteCurrency.AUD, BigDecimal.valueOf(500))
            def balance2 = BalanceHelper.makeBalance(balanceId2, SiteCurrency.AUD, BigDecimal.valueOf(600))

            def mca1 = BalanceHelper.makeMultiCurrencyAccountWithBalances(
                groupId1,
                "KID",
                BigDecimal.valueOf(2500),
                SiteCurrency.AUD,
                [balance1]
            )
            def mca2 = BalanceHelper.makeMultiCurrencyAccountWithBalances(
                groupId2,
                "KID",
                BigDecimal.valueOf(2200),
                SiteCurrency.AUD,
                [balance2]
            )
            def mcaResponse = BalanceHelper.makeMultiCurrencyAccountsResponse([mca1, mca2])
        and:
            rateClient.addRate(SiteCurrency.AUD, SiteCurrency.AUD, 1.0)
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId1)).thenReturn(Optional.of(mca1))
            when(balanceClient.getMultiCurrencyAccountById(profileId, groupId2)).thenReturn(Optional.of(mca2))

        when:
            profileGroupExcessFunds.execute(profileId)

        then:
            def moveGroupExcessFundTasks = testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null)

            moveGroupExcessFundTasks.size() == 2

            def taskData1 = jsonConverter.toObject(moveGroupExcessFundTasks[0].getData(), MoveGroupExcessFundCommand.class)
            def taskData2 = jsonConverter.toObject(moveGroupExcessFundTasks[1].getData(), MoveGroupExcessFundCommand.class)

            taskData1.profileId() == profileId
            taskData1.balanceId() in [balanceId1, balanceId2]
            taskData1.groupId() in [groupId1, groupId2]

            taskData2.profileId() == profileId
            taskData2.balanceId() in [balanceId1, balanceId2]
            taskData2.groupId() in [groupId1, groupId2]

            taskData1.groupId() != taskData2.groupId()
            taskData1.balanceId() != taskData2.balanceId()
    }

    @Unroll
    def "should not schedule task when #scenario"() {
        given:
            def profileId = 123L
            def groupId = 789L
            def profile = ProfileFactory.aProfileWithProperties([id: profileId, country: country])
        and:
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            if (mcaResponse != null) {
                when(balanceClient.getMultiCurrencyAccounts(profileId)).thenReturn(Optional.of(mcaResponse))
            }
            if (mca != null) {
                when(balanceClient.getMultiCurrencyAccountById(profileId, groupId)).thenReturn(Optional.of(mca))
            }
        when:
            profileGroupExcessFunds.execute(profileId)
            testTaskHelper.waitForTaskToBeEnqueued(TaskType.MOVE_GROUP_EXCESS_FUND.name(), null, 1)
        then: "moveGroupExcessFundTask is not scheduled"
            thrown(ConditionTimeoutException)
        where:
            scenario                                      | country    | mcaResponse                                                                                                                                         | mca
            "no applicable limits exist"                  | Country.US | null                                                                                                                                                | null
            "profile has no MCA"                          | Country.SG | BalanceHelper.makeMultiCurrencyAccountsResponse([])                                                                                                 | null
            "profile has no MCA of correct type"          | Country.AU | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccountWithBalances(789L, "TEAM", BigDecimal.valueOf(2500), SiteCurrency.AUD, [])]) | BalanceHelper.makeMultiCurrencyAccountWithBalances(789L, "TEAM", BigDecimal.valueOf(2500), SiteCurrency.AUD, [])
            "MCA has no balances with available amounts"  | Country.AU | BalanceHelper.makeMultiCurrencyAccountsResponse([BalanceHelper.makeMultiCurrencyAccountWithBalances(789L, "KID", BigDecimal.valueOf(2500), SiteCurrency.AUD, [BalanceHelper.makeBalance(101L, SiteCurrency.AUD, BigDecimal.ZERO)])]) | BalanceHelper.makeMultiCurrencyAccountWithBalances(789L, "KID", BigDecimal.valueOf(2500), SiteCurrency.AUD, [BalanceHelper.makeBalance(101L, SiteCurrency.AUD, BigDecimal.ZERO)])
    }
}
