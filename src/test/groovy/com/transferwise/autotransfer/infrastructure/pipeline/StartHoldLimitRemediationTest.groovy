package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.LaunchpadTaskService
import com.transferwise.autotransfer.model.StartHoldLimitRemediationCommand
import com.transferwise.fx.payment.SiteCurrency
import com.wise.service.task.interfaces.Money
import spock.lang.Specification
import spock.lang.Unroll

class StartHoldLimitRemediationTest extends Specification {

    StartHoldLimitRemediation startHoldLimitRemediation
    LaunchpadTaskService launchpadTaskService = Mock()
    AsiaGatewayClient asiaGatewayClient = Mock()

    def setup() {
        startHoldLimitRemediation = new StartHoldLimitRemediation(launchpadTaskService, asiaGatewayClient)
    }

    def "pipeline works as expected when external account already exists"() {
        given:
            Long profileId = 1L
            Long externalAccountRecipientId = 5L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            Long transferId = 5L
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, false)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> new ExcessMoneyAccountModel(userProfileId: profileId, recipientId: externalAccountRecipientId)
            0 * launchpadTaskService.openLaunchpadTask(profileId, null, new Money(launchpadTaskAmountCurrency, launchpadTaskAmountValue), transferId)
    }

    @Unroll
    def "pipeline works as expected when no external account present"() {
        given:
            Long profileId = 1L
            Long transferId = 3L
            BigDecimal launchpadTaskAmountValue = BigDecimal.TEN
            SiteCurrency launchpadTaskAmountCurrency = SiteCurrency.MYR
            boolean shouldCreateBalanceReservation = makeBalanceReservation
            def startHoldLimitRemediationCommand = new StartHoldLimitRemediationCommand(profileId, launchpadTaskAmountValue, launchpadTaskAmountCurrency, transferId, shouldCreateBalanceReservation)
        when:
            startHoldLimitRemediation.execute(startHoldLimitRemediationCommand)
        then:
            1 * asiaGatewayClient.getExcessMoneyAccount(profileId) >> null
            1 * launchpadTaskService.openLaunchpadTask(profileId, null, new Money(launchpadTaskAmountCurrency, launchpadTaskAmountValue), transferId)
        where:
            makeBalanceReservation << [true, false]
    }

}
