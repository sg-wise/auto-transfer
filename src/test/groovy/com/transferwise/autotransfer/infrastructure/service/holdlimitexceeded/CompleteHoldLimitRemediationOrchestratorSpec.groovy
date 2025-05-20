package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.client.asiagateway.AsiaGatewayClient
import com.transferwise.autotransfer.infrastructure.pipeline.CompleteHoldLimitRemediationOrchestrator
import com.transferwise.autotransfer.infrastructure.pipeline.holdlimitexceeded.CompleteHoldLimitRemediation
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import spock.lang.Specification
import spock.lang.Unroll

class CompleteHoldLimitRemediationOrchestratorSpec extends Specification {

    private static final Long PROFILE_ID = 10L

    CompleteHoldLimitRemediationOrchestrator completeHoldLimitRemediationOrchestrator
    CompleteHoldLimitRemediation completeHoldLimitRemediation = Mock()
    AsiaGatewayClient asiaGatewayClient = Mock()
    LaunchpadTaskRecordService launchpadTaskRecordService = Mock()

    def setup() {
        completeHoldLimitRemediationOrchestrator = new CompleteHoldLimitRemediationOrchestrator(completeHoldLimitRemediation, asiaGatewayClient, launchpadTaskRecordService)
    }

    def "execute works correctly when recipientId is profile's External Account"() {
        given:
            def recipientId = TestFixtures.TEST_RECIPIENT_ID
            def launchpadTask1 = LaunchpadTask.builder().id(111L).profileId(PROFILE_ID).balanceReservationId(1L).build()
            def launchpadTask2 = LaunchpadTask.builder().id(112L).profileId(PROFILE_ID).balanceReservationId(2L).build()
            def launchpadTask3 = LaunchpadTask.builder().id(113L).profileId(PROFILE_ID).balanceReservationId(3L).build()
        when:
            completeHoldLimitRemediationOrchestrator.execute(PROFILE_ID, recipientId, launchpadTask1.getId())
        then:
            1 * asiaGatewayClient.getExcessMoneyAccount(PROFILE_ID) >> TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)
            1 * launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(PROFILE_ID) >> List.of(launchpadTask1, launchpadTask2, launchpadTask3)
            1 * completeHoldLimitRemediation.execute({ cmd -> cmd.launchpadTaskId == launchpadTask1.getId() })
            1 * completeHoldLimitRemediation.execute({ cmd -> cmd.launchpadTaskId == launchpadTask2.getId() })
            1 * completeHoldLimitRemediation.execute({ cmd -> cmd.launchpadTaskId == launchpadTask3.getId() })
        }

    def "execute works correctly when recipientId is not profile's External Account"() {
        given:
            def recipientId = 9L
            def excessMoneyAccount = TestFixtures.aExcessMoneyRefundAccount(PROFILE_ID)
            def launchpadTask = LaunchpadTask.builder().id(111L).profileId(PROFILE_ID).balanceReservationId(3L).build()
        when:
            completeHoldLimitRemediationOrchestrator.execute(PROFILE_ID, recipientId, launchpadTask.getId())
        then:
            1 * asiaGatewayClient.getExcessMoneyAccount(PROFILE_ID) >> excessMoneyAccount
            1 * completeHoldLimitRemediation.execute({ cmd ->
                cmd.launchpadTaskId == launchpadTask.getId()
            })
    }

    def "execute works correctly when customer has no External Account"() {
        given:
            def recipientId = 9L
            def excessMoneyAccount = null
            def launchpadTask = LaunchpadTask.builder().id(111L).profileId(PROFILE_ID).balanceReservationId(3L).build()
        when:
            completeHoldLimitRemediationOrchestrator.execute(PROFILE_ID, recipientId, launchpadTask.getId())
        then:
            1 * asiaGatewayClient.getExcessMoneyAccount(PROFILE_ID) >> excessMoneyAccount
            1 * completeHoldLimitRemediation.execute({ cmd ->
                cmd.launchpadTaskId == launchpadTask.getId()
            })
    }

}
