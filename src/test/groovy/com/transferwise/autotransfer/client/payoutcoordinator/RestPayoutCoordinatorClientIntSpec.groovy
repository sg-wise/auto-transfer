package com.transferwise.autotransfer.client.payoutcoordinator

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.ninjas.interfaces.payout.enums.TransferMethod
import org.springframework.beans.factory.annotation.Autowired

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestPayoutCoordinatorClientIntSpec extends BaseIntegrationSpec {

	@Autowired
	private RestPayoutCoordinatorClient payoutCoordinatorClient

	private static final String WIREMOCK_ENDPOINT_TEST_PREFIX = "/payout-coordinator"

	def cleanup() {
		wireMockServer.resetAll()
	}

	def "getPayoutInstructionsByFlow works"() {
		given:
			def flowType = PayoutCoordinatorClient.FlowType.TARGET
			def flowId = 123L
			def expectedResponse = Arrays.asList(PayoutCoordinatorClient.PayoutInstructionDto.builder()
					.id(234L)
					.state(PayoutCoordinatorClient.State.TRANSFERRED.name())
					.amount(BigDecimal.valueOf(100))
					.currencyCode(SiteCurrency.USD.name())
					.transferMethod(TransferMethod.BALANCE.name())
					.build())
		and:
			wireMockServer.stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/v1/payout-instructions/flow/${flowType}/${flowId}"))
					.willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(expectedResponse))))
		when:
			def response = payoutCoordinatorClient.getPayoutInstructionsByFlow(flowType, flowId)
		then:
			noExceptionThrown()
			expectedResponse == response
	}
}
