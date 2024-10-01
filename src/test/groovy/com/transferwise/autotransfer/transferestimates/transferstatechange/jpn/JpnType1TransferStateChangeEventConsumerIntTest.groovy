package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.tasks.config.WkpTwTaskParams
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils
import com.transferwise.autotransfer.util.SystemOptions

import static com.transferwise.autotransfer.tasks.KafkaTopics.TRANSFER_STATE_CHANGE
import static com.transferwise.autotransfer.tasks.TaskType.SCHEDULE_ESTIMATE_VALIDATION
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn

class JpnType1TransferStateChangeEventConsumerIntTest extends BaseIntegrationSpec {

    def "verify that TSCE is consumed and task is created if handler is found."() {
        given:
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));

            def event = TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute();
        when:
            wkpTestService.sendJsonMessage(TRANSFER_STATE_CHANGE, event.transferId, event)
        then:
            testTaskHelper.waitForTaskToBeEnqueued(SCHEDULE_ESTIMATE_VALIDATION.name(), null);
            testTaskHelper.waitForTaskToBeEnqueued(SCHEDULE_ESTIMATE_VALIDATION.name(), WkpTwTaskParams.WKP_SUB_TYPE);
    }
}
