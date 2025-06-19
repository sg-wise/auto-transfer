package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import spock.lang.Specification

class CompleteHoldLimitRemediationOrchestratorSpec extends Specification {

    private static final Long PROFILE_ID = 10L

    CompleteHoldLimitRemediationOrchestrator completeHoldLimitRemediationOrchestrator
    CompleteHoldLimitRemediation completeHoldLimitRemediation = Mock()
    LaunchpadTaskRecordService launchpadTaskRecordService = Mock()

    def setup() {
        completeHoldLimitRemediationOrchestrator = new CompleteHoldLimitRemediationOrchestrator(completeHoldLimitRemediation, launchpadTaskRecordService)
    }

    def "execute works correctly when remediation method is setting of excess money account"() {
        given:
            def recipientId = TestFixtures.TEST_RECIPIENT_ID
            def launchpadTask1 = LaunchpadTask.builder().id(111L).profileId(PROFILE_ID).balanceReservationId(1L).build()
            def launchpadTask2 = LaunchpadTask.builder().id(112L).profileId(PROFILE_ID).balanceReservationId(2L).build()
            def launchpadTask3 = LaunchpadTask.builder().id(113L).profileId(PROFILE_ID).balanceReservationId(3L).build()
        when:
            completeHoldLimitRemediationOrchestrator.execute(HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT, PROFILE_ID, recipientId, launchpadTask1.getId())
        then:
            1 * launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(PROFILE_ID) >> List.of(launchpadTask1, launchpadTask2, launchpadTask3)
            1 * completeHoldLimitRemediation.execute({ cmd -> cmd.launchpadTaskId == launchpadTask1.getId() })
            1 * completeHoldLimitRemediation.execute({ cmd -> cmd.launchpadTaskId == launchpadTask2.getId() })
            1 * completeHoldLimitRemediation.execute({ cmd -> cmd.launchpadTaskId == launchpadTask3.getId() })
    }

    def "execute works correctly when remediation method is a one time refund to a specified recipient"() {
        given:
            def recipientId = 9L
            def launchpadTask = LaunchpadTask.builder().id(111L).profileId(PROFILE_ID).balanceReservationId(3L).build()
        when:
            completeHoldLimitRemediationOrchestrator.execute(HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT, PROFILE_ID, recipientId, launchpadTask.getId())
        then:
            1 * completeHoldLimitRemediation.execute({ cmd ->
                cmd.launchpadTaskId == launchpadTask.getId()
            })
    }
}
