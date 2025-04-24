package com.transferwise.autotransfer.persistence.repository

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.LaunchpadTask
import org.springframework.beans.factory.annotation.Autowired

class LaunchpadTaskRepositoryIntSpec extends BaseIntegrationSpec {

    @Autowired
    LaunchpadTaskRepository repository

    def setup() {
        repository.deleteAll()
    }

    def "Spring data jdbc repo works"() {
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
    }
}
