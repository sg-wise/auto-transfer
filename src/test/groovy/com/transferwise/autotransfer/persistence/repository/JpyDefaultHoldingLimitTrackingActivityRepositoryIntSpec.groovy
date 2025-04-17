package com.transferwise.autotransfer.persistence.repository

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivity
import com.transferwise.autotransfer.persistence.repository.jpydefaultholdinglimitnotif.JpyDefaultHoldingLimitTrackingActivityRepository
import org.springframework.beans.factory.annotation.Autowired

import java.time.Instant

class JpyDefaultHoldingLimitTrackingActivityRepositoryIntSpec extends BaseIntegrationSpec {
    def PROFILE_ID = 123L;

    @Autowired
    JpyDefaultHoldingLimitTrackingActivityRepository repository;

    def setup() {
        repository.deleteAll()
    }

    def "Spring data jdbc repo works"() {
        when:
            Instant now = Instant.parse("2025-01-01T10:00:00Z")

            var createdEntry = repository.save(
                JpyDefaultHoldingLimitTrackingActivity.builder()
                    .userProfileId(PROFILE_ID)
                    .startedAt(now)
                    .build()
            )
        then:
            createdEntry.id != null
            createdEntry.startedAt == now
            createdEntry.createdAt
            createdEntry.updatedAt
    }
}
