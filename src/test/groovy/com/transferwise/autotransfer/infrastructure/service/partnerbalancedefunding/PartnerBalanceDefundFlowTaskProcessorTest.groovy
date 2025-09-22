package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.infrastructure.service.BankingPartnerBalanceAutoDefundingService
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.PartnerFactory.anAutoDefundPartnerConfig
import static com.transferwise.autotransfer.tasks.TaskType.PARTNER_BALANCE_AUTO_DEFUND_FLOW_EXECUTION

class PartnerBalanceDefundFlowTaskProcessorTest extends Specification {

    private static final Long BALANCE_ID = 123L

    private ObjectMapper mapper = TestObjectMapper.instance
    private PartnerBalanceDefundFlowTaskProcessor processor
    private BankingPartnerBalanceAutoDefundingService defundingService;

    def setup() {
        processor = new PartnerBalanceDefundFlowTaskProcessor(
                defundingService = Mock(BankingPartnerBalanceAutoDefundingService)
        )
    }

    def "should process AutoDefundPartnerConfig successfully"() {
        given:
            def taskData = new DefundingFlowData(BALANCE_ID, anAutoDefundPartnerConfig())
            byte[] configBytes = mapper.writeValueAsBytes(taskData)
            def task = new Task(type: PARTNER_BALANCE_AUTO_DEFUND_FLOW_EXECUTION.name(),
                    data: configBytes)
        when:
            def result = processor.process(task)
        then:
            1 * defundingService.execute(anAutoDefundPartnerConfig(), task.id, BALANCE_ID)

        and:
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "should handle exceptions and return COMMIT_AND_RETRY"() {
        given:
            def task = new Task(type: PARTNER_BALANCE_AUTO_DEFUND_FLOW_EXECUTION.name(),
                    data: "invalid json that will cause an exception".bytes)
        when:
            def result = processor.process(task)
        then:
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
