package com.transferwise.autotransfer.api.indiainpersonkyc

import com.transferwise.autotransfer.infrastructure.service.indiainpersonkyc.IndiaInPersonKycDeferredTopupSetupService
import org.springframework.http.HttpStatus
import spock.lang.Specification

class IndiaInPersonKycDeferredTopupSetupControllerTest extends Specification {

    IndiaInPersonKycDeferredTopupSetupController controller

    IndiaInPersonKycDeferredTopupSetupService deferredTopupSetupService = Mock()

    static final Long PROFILE_ID = 12345L
    static final UUID END_TO_END_ID = UUID.randomUUID()

    def setup() {
        controller = new IndiaInPersonKycDeferredTopupSetupController(deferredTopupSetupService)
    }

    def "setupDeferredTopup delegates to service and returns 200 OK"() {
        given:
            def request = buildRequest()
        when:
            def response = controller.setupDeferredTopup(request)
        then:
            1 * deferredTopupSetupService.createTask(request)
            response.statusCode == HttpStatus.OK
    }

    def "setupDeferredTopup propagates exception from service"() {
        given:
            def request = buildRequest()
        when:
            controller.setupDeferredTopup(request)
        then:
            1 * deferredTopupSetupService.createTask(request) >> { throw new RuntimeException("Task creation failed") }
            thrown(RuntimeException)
    }

    private IndiaInPersonKycDeferredTopupSetupRequest buildRequest() {
        return IndiaInPersonKycDeferredTopupSetupRequest.builder()
            .profileId(PROFILE_ID)
            .sourceCurrency("GBP")
            .targetCurrency("INR")
            .targetAmount(new BigDecimal("50000.00"))
            .endToEndId(END_TO_END_ID)
            .build()
    }
}
