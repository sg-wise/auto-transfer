package com.transferwise.autotransfer.tasks.consumers

import com.transferwise.autotransfer.tasks.consumers.DepositIssueFoundEventConsumer
import com.transferwise.linking.event.DepositIssueFoundEvent
import spock.lang.Specification

import static com.transferwise.linking.constant.DepositIssueType.*
import static com.transferwise.linking.constant.SenderIdentificationMethod.APPROVED_SENDER_ACCOUNT
import static com.transferwise.linking.constant.SenderIdentificationMethod.BREF
import static com.transferwise.linking.constant.SenderIdentificationMethod.MANUAL
import static com.transferwise.linking.constant.SenderIdentificationMethod.NOT_APPLICABLE
import static com.transferwise.linking.constant.SenderIdentificationMethod.PREF
import static com.transferwise.linking.constant.SenderIdentificationMethod.TAX_ID
import static com.transferwise.linking.constant.SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT

class DepositIssueFoundEventConsumerTest extends Specification {

    def "test preconditions are satisfied"() {
        expect:
            DepositIssueFoundEvent event = new DepositIssueFoundEvent()
            event.setSenderProfileId(profileId)
            event.setBankTransactionId(transactionId)
            event.setIdentifiedBy(identifiedBy)
            event.setIssueType(issueType)

        DepositIssueFoundEventConsumer consumer = new DepositIssueFoundEventConsumer()
            consumer.isPreconditionSatisfied(event) == result
        where:
            profileId | transactionId | identifiedBy           | issueType        | result
            1L        | 1L            | VIRTUAL_ESCROW_ACCOUNT | BALANCE_FALLBACK | true
            1L        | 1L            | APPROVED_SENDER_ACCOUNT| BALANCE_FALLBACK | true
            1L        | 1L            | TAX_ID                 | BALANCE_FALLBACK | true
            1L        | null          | VIRTUAL_ESCROW_ACCOUNT | BALANCE_FALLBACK | false
            null      | 1L            | VIRTUAL_ESCROW_ACCOUNT | BALANCE_FALLBACK | false
            1L        | 1L            | MANUAL                 | BALANCE_FALLBACK | false
            1L        | 1L            | NOT_APPLICABLE         | BALANCE_FALLBACK | false

            1L        | 1L            | VIRTUAL_ESCROW_ACCOUNT | B_REF_MISMATCH   | true
            1L        | 1L            | APPROVED_SENDER_ACCOUNT| B_REF_MISMATCH   | true
            1L        | 1L            | TAX_ID                 | B_REF_MISMATCH   | true
            1L        | null          | VIRTUAL_ESCROW_ACCOUNT | B_REF_MISMATCH   | false
            null      | 1L            | VIRTUAL_ESCROW_ACCOUNT | B_REF_MISMATCH   | false
            1L        | 1L            | MANUAL                 | B_REF_MISMATCH   | false
            1L        | 1L            | NOT_APPLICABLE         | B_REF_MISMATCH  | false

            1L        | 1L            | VIRTUAL_ESCROW_ACCOUNT | DEPOSIT_NO_ORDER | true
            1L        | 1L            | APPROVED_SENDER_ACCOUNT| DEPOSIT_NO_ORDER | true
            1L        | 1L            | TAX_ID                 | DEPOSIT_NO_ORDER | true
            1L        | null          | VIRTUAL_ESCROW_ACCOUNT | DEPOSIT_NO_ORDER | false
            null      | 1L            | VIRTUAL_ESCROW_ACCOUNT | DEPOSIT_NO_ORDER | false
            1L        | 1L            | MANUAL                 | DEPOSIT_NO_ORDER | false
            1L        | 1L            | NOT_APPLICABLE         | DEPOSIT_NO_ORDER  | false

            1L        | 1L            | VIRTUAL_ESCROW_ACCOUNT | NAME_MISMATCH    | false
            1L        | 1L            | VIRTUAL_ESCROW_ACCOUNT | PROFILE_MISMATCH | false


            // Random deposit flow
            1L        | 1L            | NOT_APPLICABLE          | RANDOM_DEPOSIT    | true
            1L        | 1L            | PREF                    | RANDOM_DEPOSIT    | false
            1L        | 1L            | BREF                    | RANDOM_DEPOSIT    | false
            1L        | 1L            | APPROVED_SENDER_ACCOUNT | RANDOM_DEPOSIT    | false
            1L        | 1L            | TAX_ID                  | RANDOM_DEPOSIT    | false
            1L        | 1L            | VIRTUAL_ESCROW_ACCOUNT  | RANDOM_DEPOSIT    | false
            1L        | 1L            | MANUAL                  | RANDOM_DEPOSIT    | false
    }
}
