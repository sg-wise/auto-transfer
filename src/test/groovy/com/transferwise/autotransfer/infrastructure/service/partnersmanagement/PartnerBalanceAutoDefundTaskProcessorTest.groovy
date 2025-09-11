package com.transferwise.autotransfer.infrastructure.service.partnersmanagement

import com.fasterxml.jackson.databind.ObjectMapper
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.tasks.processor.PartnerBalanceAutoDefundTaskProcessor
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.PartnerFactory.anAutoDefundPartnerConfig

class PartnerBalanceAutoDefundTaskProcessorTest extends Specification {

    private ObjectMapper mapper = TestObjectMapper.instance
    private PartnerBalanceAutoDefundTaskProcessor processor

    def setup() {
        processor = new PartnerBalanceAutoDefundTaskProcessor()
    }

    def "should process AutoDefundPartnerConfig successfully"() {
        given:
            def partnerConfig = anAutoDefundPartnerConfig()
            byte[] configBytes = mapper.writeValueAsBytes(partnerConfig)
            def task = new Task(type: TaskType.PARTNER_BALANCE_AUTO_DEFUND.name(),
                    data: configBytes)
        when:
            def result = processor.process(task)
        then:
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }

    def "should handle exceptions and return COMMIT_AND_RETRY"() {
        given:
            def task = new Task(type: TaskType.PARTNER_BALANCE_AUTO_DEFUND.name(),
                    data: "invalid json that will cause an exception".bytes)
        when:
            def result = processor.process(task)
        then:
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.COMMIT_AND_RETRY
    }
}
