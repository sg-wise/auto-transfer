package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding

import com.transferwise.t4b.partnersmanagement.client.core.domain.Configuration
import spock.lang.Specification

class PartnerAutoDefundTaskSchedulerRegistrarTest extends Specification {

    private PartnerAutoDefundTaskSchedulerRegistrar registrar
    private PartnerAutoDefundTaskSchedulerJobService jobService = Mock()

    def setup() {
        registrar = new PartnerAutoDefundTaskSchedulerRegistrar(jobService)
    }

    def "Should trigger job registry flow from new Configuration callback"() {
        when:
            registrar.processNewConfiguration(new Configuration("50", Set.of()))
        then:
            1 * jobService.ensureAllAutoTransferTaskSchedulersRegistered()
    }

    def "Should trigger job registry flow from notification callback"() {
        when:
            registrar.processNotification(new Configuration("50", Set.of()))
        then:
            1 * jobService.ensureAllAutoTransferTaskSchedulersRegistered()
    }
}
