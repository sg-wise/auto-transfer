package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.transferwise.linking.event.DepositIssueFoundEvent
import com.wise.common.security.RequestContext
import com.wise.common.security.spiffe.SpiffeConstants
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification
import spock.lang.Subject

class DepositIssueControllerTest extends Specification {

    def pipeline = Mock(DepositIssueTransferPipeline)

    @Subject
    private DepositIssueController controller = new DepositIssueController(pipeline)

    def "should throw if setIdentifiedBy is not manual and type is not balance fallback"() {
        given:
            def depositIssueFoundEvent = new DepositIssueFoundEvent()
            depositIssueFoundEvent.setIdentifiedBy(SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
        when:
            controller.submitDepositIssue(mockRequestContext(), depositIssueFoundEvent)
        then:
            def ex = thrown(ResponseStatusException)
            ex.getStatusCode() == HttpStatusCode.valueOf(HttpStatus.BAD_REQUEST.value())
            ex.reason == "Type: VIRTUAL_ESCROW_ACCOUNT is not supported"
    }


    def "should not throw if setIdentifiedBy is not manual and type is balance fallback"() {
        given:
            def depositIssueFoundEvent = new DepositIssueFoundEvent()
            depositIssueFoundEvent.setIdentifiedBy(SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
            depositIssueFoundEvent.setIssueType(DepositIssueType.BALANCE_FALLBACK)
        when:
            controller.submitDepositIssue(mockRequestContext(), depositIssueFoundEvent)
        then:
            notThrown(ResponseStatusException)
    }

    def "should not throw if setIdentifiedBy is manual and type is not balance fallback"() {
        given:
            def depositIssueFoundEvent = new DepositIssueFoundEvent()
            depositIssueFoundEvent.setIdentifiedBy(SenderIdentificationMethod.MANUAL)
        when:
            controller.submitDepositIssue(mockRequestContext(), depositIssueFoundEvent)
        then:
            notThrown(ResponseStatusException)
    }

    def "should not throw if setIdentifiedBy is manual and type is balance fallback"() {
        given:
            def depositIssueFoundEvent = new DepositIssueFoundEvent()
            depositIssueFoundEvent.setIdentifiedBy(SenderIdentificationMethod.MANUAL)
            depositIssueFoundEvent.setIssueType(DepositIssueType.BALANCE_FALLBACK)
        when:
            controller.submitDepositIssue(mockRequestContext(), depositIssueFoundEvent)
        then:
            notThrown(ResponseStatusException)
    }

    def mockRequestContext() {
        def requestContext = Mock(RequestContext)
        def request = Mock(RequestContext.Request)
        request.getHeader(SpiffeConstants.DEFAULT_SPIFFE_ID_HEADER) >>
                "spiffe://main.production.transferwise.spire/tw-backoffice-edge-service"
        requestContext.getRequest() >> request
        return requestContext
    }
}
