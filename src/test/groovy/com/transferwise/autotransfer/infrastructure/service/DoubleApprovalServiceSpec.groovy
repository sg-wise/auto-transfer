package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.manuallinker.ManualLinkerClient
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.linking.api.dto.ApiResponse
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse
import com.wise.linkstate.interfaces.legacy.LegacyLinkType
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

class DoubleApprovalServiceSpec extends Specification {

	private DoubleApprovalService service

	private ISystemOptionService mockSystemOptionService
	private ManualLinkerClient mockManualLinkerClient

	def setup() {
		mockManualLinkerClient = Mock(ManualLinkerClient)
		mockSystemOptionService = Mock(ISystemOptionService)
		service = new DoubleApprovalService(mockSystemOptionService, mockManualLinkerClient)
	}

	@Unroll
	def "DoubleApprovalService does not call manual linker when not required"() {
		given:
			mockSystemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_TOPUP, false) >> doubleApprovalOnManualTopUp
			mockSystemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_REFUND, false) >> doubleApprovalOnManualRefund

		when:
			def response = service.shouldRequireDoubleApproval(DoubleApprovalService.DoubleApprovalRequest.builder()
					.isManual(isManual)
					.linkableObjectId(11L)
					.linkType(LegacyLinkType.RECEIVE)
					.reviewerId(111L)
					.bankTransactionId(11L)
					.build(), isBalanceTopUp)
		then:
            !response.isRequired()
			response.remark == null
		and:
			0 * mockManualLinkerClient.checkDoubleApproval(_)
		where:
			isManual | doubleApprovalOnManualTopUp   | doubleApprovalOnManualRefund | isBalanceTopUp
			true     | false                         | false                        | false
			true     | true                          | false                        | false
			true     | false                         | true                         | true
			false    | true                          | true                         | true
	}

	@Unroll
	def "DoubleApprovalService requires double approval when check fails"() {
		given:
			mockSystemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_TOPUP, false) >> doubleApprovalOnManualTopUp
			mockSystemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_REFUND, false) >> doubleApprovalOnManualRefund

		when:
			def response = service.shouldRequireDoubleApproval(DoubleApprovalService.DoubleApprovalRequest.builder()
					.isManual(true)
					.linkableObjectId(11L)
					.linkType(LegacyLinkType.RECEIVE)
					.reviewerId(111L)
					.bankTransactionId(11L)
					.build(), isBalanceTopUp)
		then:
            response.isRequired()
			response.remark == "Forced double approval - system error"
		and:
			1 * mockManualLinkerClient.checkDoubleApproval(_, _, _, _) >> { ->
				if (callException) throw new RuntimeException("boom !")
				return Mono.just(new ApiResponse(false, "message"))
			}
		where:
			doubleApprovalOnManualTopUp   | doubleApprovalOnManualRefund | isBalanceTopUp | callException
			true                          | false                        | true           | false
			true                          | true                         | true           | false
			false                         | true                         | false          | false
			false                         | true                         | false          | true
	}

	@Unroll
	def "DoubleApprovalService returns DoubleApprovalResponse as expected"() {
		given:
			mockSystemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_TOPUP, false) >> true
			mockSystemOptionService.getBooleanValue(SystemOptions.ENABLE_DOUBLE_APPROVAL_ON_MANUAL_REFUND, false) >> true

		when:
			def response = service.shouldRequireDoubleApproval(DoubleApprovalService.DoubleApprovalRequest.builder()
					.isManual(true)
					.bankTransactionId(10L)
					.linkableObjectId(11L)
					.linkType(LegacyLinkType.RECEIVE)
					.reviewerId(111L)
					.build(), true)
		then:
			response.isRequired() == isRequired
			response.remark == remark
			response.reason == "the reason"
		and:
			1 * mockManualLinkerClient.checkDoubleApproval(_, _, _, _) >> { args ->
				assert args[0] == 10L
				assert args[1] == 11L
				assert args[2] == LegacyLinkType.RECEIVE
				assert args[3] == 111L

				return Mono.just(new ApiResponse(DoubleApprovalResponse.builder()
						.required(isRequired)
						.remark(remark)
						.reason("the reason")
						.build())
				)
			}
		where:
			isRequired | remark
			true       | "the remark"
			true       | null
			false      | null
	}
}
