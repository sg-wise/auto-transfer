package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.config.TestServiceConfiguration
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.test.context.ContextConfiguration
import spock.lang.Specification

@Configuration
@ContextConfiguration
@Import(TestServiceConfiguration)
class DepositIssuePipelineIntegrationTest extends Specification {

	@Autowired
	@Qualifier("deposit_issue_pipeline")
	DepositIssueTransferPipeline depositIssuePipeline

	def "Verify full pipeline for a deposit issue event" () {
		when:
			depositIssuePipeline.process(EventFactory.aDepositIssueEvent(), UUID.randomUUID())
		then:
			noExceptionThrown()
	}
}
