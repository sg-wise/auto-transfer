package com.transferwise.autotransfer.persistence.repository

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

class LaunchpadTaskRepositoryIntSpec extends BaseIntegrationSpec {

    @Autowired
    LaunchpadTaskRepository repository

    def setup() {
        repository.deleteAll()
    }

    @Unroll
    def "Spring data jdbc repo works with closingReason: #description column"() {
        given:
            def profileId = 2L
            def balanceReservationId = 3L
        when:
            var createdEntry = repository.save(
                LaunchpadTask.builder()
                    .profileId(profileId)
                    .balanceReservationId(balanceReservationId)
                    .build()
            )
        then:
            createdEntry.id != null
            createdEntry.createdAt
            createdEntry.updatedAt
            createdEntry.createdAt == createdEntry.updatedAt
            createdEntry.closedAt == null
        when:
            createdEntry.setClosingReason(closingReason)
            repository.save(createdEntry)
            def retrievedTask = repository.findById(createdEntry.id).get()
        then:
            retrievedTask.closingReason == closingReason
        where:
            description | closingReason
            "null"      | null
            "valid"     | LaunchpadTaskClosingReason.REFUND_TO_SENDER
    }
}
