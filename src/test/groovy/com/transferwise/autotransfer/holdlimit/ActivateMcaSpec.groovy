package com.transferwise.autotransfer.holdlimit

import com.transferwise.autotransfer.infrastructure.service.MCADeactivationLogService
import com.transferwise.autotransfer.infrastructure.service.MCADeactivationService
import spock.lang.Specification

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.ACTIVATE

class ActivateMcaSpec extends Specification {

    def logService = Mock(MCADeactivationLogService)
    def mcaService = Mock(MCADeactivationService)
    def activateMca = new ActivateMca(logService, mcaService)

    def "activates MCA and records activation when the latest log is deactivated"() {
        when:
            activateMca.execute(123L)

        then:
            1 * logService.latestLogIsDeactivate(123L) >> true
            1 * mcaService.activateMcaWithSafeDepositAccountActivation(123L)
            1 * logService.log(123L, ACTIVATE)
            0 * _
    }

    def "does not activate when the latest log is not deactivated"() {
        when:
            activateMca.execute(123L)

        then:
            1 * logService.latestLogIsDeactivate(123L) >> false
            0 * _
    }

    def "does not log activation when activation fails"() {
        given:
            def failure = new IllegalStateException('activation failed')

        when:
            activateMca.execute(123L)

        then:
            1 * logService.latestLogIsDeactivate(123L) >> true
            1 * mcaService.activateMcaWithSafeDepositAccountActivation(123L) >> { throw failure }
            0 * logService.log(_, _)
            def exception = thrown(IllegalStateException)
            exception.is(failure)
    }
}
