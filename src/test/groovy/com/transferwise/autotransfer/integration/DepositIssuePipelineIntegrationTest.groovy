package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.config.TestServiceConfiguration
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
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
		given:
			initializeSecurityContext()
		when:
			depositIssuePipeline.process(EventFactory.aDepositIssueFoundEventNoOrderManual(), UUID.randomUUID(), null)
		then:
			noExceptionThrown()
	}

	def initializeSecurityContext() {
		Authentication mockAuth = Mock(Authentication)
		mockAuth.getPrincipal() >> "alma@korte.hu"
		SecurityContextHolder.getContext().setAuthentication(mockAuth)
	}
}
