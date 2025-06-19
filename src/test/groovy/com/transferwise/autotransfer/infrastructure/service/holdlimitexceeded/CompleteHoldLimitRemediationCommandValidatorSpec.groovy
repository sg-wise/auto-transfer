package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded

import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommandDto
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod
import spock.lang.Specification
import spock.lang.Unroll

class CompleteHoldLimitRemediationCommandValidatorSpec extends Specification {

    CompleteHoldLimitRemediationCommandValidator validator

    def setup() {
        validator = new CompleteHoldLimitRemediationCommandValidator()
    }

    @Unroll
    def "validate method returns true for valid command"(HoldLimitRemediationMethod method, Long recipientId, String depositPaymentId) {
        given:
            def command = new CompleteHoldLimitRemediationCommandDto(method, null, recipientId, depositPaymentId)
        when:
            def result = validator.validate(command)
        then:
            result
        where:
            method                                                            | recipientId | depositPaymentId
            HoldLimitRemediationMethod.REFUND_TO_SENDER                       | null        | "someIdempotencyId"
            HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT | 1L          | null
            HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT                   | 1L          | null
    }

    @Unroll
    def "validate method returns false for valid command"(HoldLimitRemediationMethod method) {
        given:
            def command = new CompleteHoldLimitRemediationCommandDto(method, null, null, null)
        when:
            def result = validator.validate(command)
        then:
            !result
        where:
            method << [HoldLimitRemediationMethod.REFUND_TO_SENDER, HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT, HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT]
    }
}
