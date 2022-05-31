package com.transferwise.autotransfer.persistence.repository

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.persistence.model.AutoTransfer
import org.springframework.beans.factory.annotation.Autowired

import java.time.ZoneOffset

import static spock.util.matcher.HamcrestMatchers.closeTo
import static spock.util.matcher.HamcrestSupport.expect

class AutoTransferRepositoryIntSpec extends BaseIntegrationSpec {

	@Autowired
	AutoTransferRepository repository

	def "Spring data jdbc repo works" () {
		when:
			var createdEntry = repository.save(
					AutoTransfer.builder()
					.sourceEventType("DEPOSIT")
					.sourceEventId("ABC123")
					.sourceEventMetadata("{}")
					.flowType("RECEIVE_INR_FLOW")
					.transferId(1L)
					.build()
			)
		then:
			createdEntry.id
			createdEntry.createdAt
		when:
			var readEntry = repository.findById(createdEntry.id).get()
		then:
			createdEntry.id == readEntry.id
			expect createdEntry.createdAt.toInstant(ZoneOffset.UTC).toEpochMilli(), closeTo(readEntry.createdAt.toInstant(ZoneOffset.UTC).toEpochMilli(), 5)
			createdEntry.sourceEventId == readEntry.sourceEventId
			createdEntry.sourceEventType == readEntry.sourceEventType
			createdEntry.sourceEventMetadata == readEntry.sourceEventMetadata
			createdEntry.transferId == readEntry.transferId
	}
}
