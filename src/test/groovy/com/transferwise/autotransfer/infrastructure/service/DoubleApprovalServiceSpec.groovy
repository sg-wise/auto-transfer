package com.transferwise.autotransfer.infrastructure.service

import com.transferwise.autotransfer.client.manuallinker.ManualLinkerClient
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor
import com.transferwise.linking.api.dto.ApiResponse
import com.transferwise.linking.api.dto.manual.DoubleApprovalResponse
import com.wise.linkstate.interfaces.legacy.LegacyLinkType
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

class DoubleApprovalServiceSpec extends Specification {

	private DoubleApprovalService service

	private ManualLinkerClient mockManualLinkerClient

	def setup() {
		mockManualLinkerClient = Mock(ManualLinkerClient)
		service = new DoubleApprovalService(mockManualLinkerClient)
	}

	@Unroll
	def "DoubleApprovalService does not call manual linker when not required"() {
		when:
			def response = service.shouldRequireDoubleApproval(
                false,
                11L,
                12L,
                LegacyLinkType.RECEIVE,
                new Actor.BackofficeActor('backofficeId123', 123L)
            )
		then:
            !response.isRequired()
			response.remark == null
		and:
			0 * mockManualLinkerClient.checkDoubleApproval(_)
	}

	@Unroll
	def "DoubleApprovalService requires double approval when check fails"() {
		when:
			def response = service.shouldRequireDoubleApproval(
                true,
                11L,
                12L,
                LegacyLinkType.RECEIVE,
                new Actor.BackofficeActor('backofficeId123', 123L)
            )
		then:
            response.isRequired()
			response.remark == "Forced double approval - system error"
		and:
			1 * mockManualLinkerClient.checkDoubleApproval(_, _, _, _, _) >> { ->
				if (callException) throw new RuntimeException("boom !")
				return Mono.just(new ApiResponse(false, "message"))
			}
		where:
            callException << [true, false]
	}

	@Unroll
	def "DoubleApprovalService returns DoubleApprovalResponse as expected"() {
		when:
			def response = service.shouldRequireDoubleApproval(
                true,
                11L,
                12L,
                LegacyLinkType.RECEIVE,
                new Actor.BackofficeActor('backofficeId123', 123L)
            )
		then:
			response.isRequired() == isRequired
			response.remark == remark
			response.reason == "the reason"
		and:
			1 * mockManualLinkerClient.checkDoubleApproval(
                11L,
                12L,
                LegacyLinkType.RECEIVE,
                123L,
                'backofficeId123'
            ) >> { args ->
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
