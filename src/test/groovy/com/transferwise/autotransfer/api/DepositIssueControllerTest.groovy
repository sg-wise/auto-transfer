package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline
import com.transferwise.autotransfer.model.DepositIssueParams
import com.transferwise.linking.constant.DepositIssueType
import com.transferwise.linking.constant.SenderIdentificationMethod
import com.wise.common.security.CaseUnauthorizedException
import com.wise.common.security.RequestContext
import com.wise.common.security.oauth.interfaces.CaseBasedValidator
import com.wise.common.security.spiffe.SpiffeConstants
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification
import spock.lang.Subject

class DepositIssueControllerTest extends Specification {

    private static final Long SENDER_PROFILE_ID = 12345L

    def pipeline = Mock(DepositIssueTransferPipeline)
    def caseBasedValidator = Mock(CaseBasedValidator)

    @Subject
    private DepositIssueController controller = new DepositIssueController(pipeline, caseBasedValidator)

    def "should throw if setIdentifiedBy is not manual and type is not balance fallback"() {
        given:
            def eventParams = DepositIssueParams.builder()
                .senderProfileId(SENDER_PROFILE_ID)
                .identifiedBy(SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
                .build()
        when:
            controller.submitDepositIssue(mockRequestContext(), eventParams)
        then:
            def ex = thrown(ResponseStatusException)
            ex.getStatusCode() == HttpStatusCode.valueOf(HttpStatus.BAD_REQUEST.value())
            ex.reason == "Type: VIRTUAL_ESCROW_ACCOUNT is not supported"
    }


    def "should not throw if setIdentifiedBy is not manual and type is balance fallback"() {
        given:
            def eventParams = DepositIssueParams.builder()
                .senderProfileId(SENDER_PROFILE_ID)
                .identifiedBy(SenderIdentificationMethod.VIRTUAL_ESCROW_ACCOUNT)
                .issueType(DepositIssueType.BALANCE_FALLBACK)
                .build()
        when:
            controller.submitDepositIssue(mockRequestContext(), eventParams)
        then:
            notThrown(ResponseStatusException)
    }

    def "should not throw if setIdentifiedBy is manual and type is not balance fallback"() {
        given:
            def eventParams = DepositIssueParams.builder()
                .senderProfileId(SENDER_PROFILE_ID)
                .identifiedBy(SenderIdentificationMethod.MANUAL)
                .build()
        when:
            controller.submitDepositIssue(mockRequestContext(), eventParams)
        then:
            notThrown(ResponseStatusException)
    }

    def "should not throw if setIdentifiedBy is manual and type is balance fallback"() {
        given:
            def eventParams = DepositIssueParams.builder()
                .senderProfileId(SENDER_PROFILE_ID)
                .identifiedBy(SenderIdentificationMethod.MANUAL)
                .issueType(DepositIssueType.BALANCE_FALLBACK)
                .build()
        when:
            controller.submitDepositIssue(mockRequestContext(), eventParams)
        then:
            notThrown(ResponseStatusException)
    }

    def "should authorize the sender profile via case based access before processing"() {
        given:
            def context = mockRequestContext()
            def eventParams = DepositIssueParams.builder()
                .senderProfileId(SENDER_PROFILE_ID)
                .identifiedBy(SenderIdentificationMethod.MANUAL)
                .build()
        when:
            controller.submitDepositIssue(context, eventParams)
        then:
            1 * caseBasedValidator.authorizeForProfile(context, SENDER_PROFILE_ID.toString())
        then:
            1 * pipeline.process(eventParams, 0L, _)
    }

    def "should not process deposit issue when case based access check fails"() {
        given:
            def context = mockRequestContext()
            def eventParams = DepositIssueParams.builder()
                .senderProfileId(SENDER_PROFILE_ID)
                .identifiedBy(SenderIdentificationMethod.MANUAL)
                .build()
            caseBasedValidator.authorizeForProfile(context, SENDER_PROFILE_ID.toString()) >> {
                throw CaseUnauthorizedException.unauthorized("not assigned")
            }
        when:
            controller.submitDepositIssue(context, eventParams)
        then:
            thrown(CaseUnauthorizedException)
            0 * pipeline._
    }

    def "should reject request without sender profile id before case based access check"() {
        given:
            def eventParams = DepositIssueParams.builder()
                .identifiedBy(SenderIdentificationMethod.MANUAL)
                .build()
        when:
            controller.submitDepositIssue(mockRequestContext(), eventParams)
        then:
            def ex = thrown(ResponseStatusException)
            ex.getStatusCode() == HttpStatusCode.valueOf(HttpStatus.BAD_REQUEST.value())
            ex.reason == "senderProfileId is required"
            0 * caseBasedValidator._
            0 * pipeline._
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
