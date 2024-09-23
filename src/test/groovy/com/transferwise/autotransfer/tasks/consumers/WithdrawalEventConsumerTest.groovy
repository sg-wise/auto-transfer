package com.transferwise.autotransfer.tasks.consumers


import com.transferwise.autotransfer.infrastructure.service.BalanceLimitService
import com.wise.balance.interfaces.event.v2.WithdrawalEvent
import spock.lang.Specification

class WithdrawalEventConsumerTest extends Specification {

    BalanceLimitService balanceLimitService = Mock()

    def "test filterAndTransform works correctly"() {
        given:
            WithdrawalEvent event = new WithdrawalEvent()
            balanceLimitService.shouldMcaActivate(event.getProfileId()) >> shouldMcaActivate
        expect:
            WithdrawalEventConsumer consumer = new WithdrawalEventConsumer(balanceLimitService)
            consumer.shouldMcaActivateProfile(event.getProfileId()) == result
        where:
            shouldMcaActivate || result
            true              || true
            false             || false
    }
}
