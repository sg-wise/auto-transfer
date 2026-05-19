package com.transferwise.autotransfer.tasks.config

import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import spock.lang.Specification
import spock.lang.Unroll

class DepositIssueEventHandlingConfigurationTest extends Specification {

    DepositIssueEventHandlingConfiguration configuration

    def setup() {
        configuration = new DepositIssueEventHandlingConfiguration(Mock(TaskConfigurationHelper))
    }

    @Unroll
    def "isPreconditionSatisfied returns #expected for #issueType identified by #identifiedBy"() {
        given:
            def event = EventFactory.DepositIssueFoundEventBuilder
                .aDepositIssueFoundEvent(issueType, identifiedBy)
                .build()

        expect:
            configuration.isPreconditionSatisfied(event) == expected

        where:
            issueType                         | identifiedBy                                     || expected
            DepositIssueType.DEPOSIT_NO_ORDER | SenderIdentificationMethod.LINKED_SENDER_ACCOUNT || true
            DepositIssueType.DEPOSIT_NO_ORDER | SenderIdentificationMethod.MANUAL                || false
            DepositIssueType.RANDOM_DEPOSIT   | SenderIdentificationMethod.NOT_APPLICABLE        || true
    }
}
