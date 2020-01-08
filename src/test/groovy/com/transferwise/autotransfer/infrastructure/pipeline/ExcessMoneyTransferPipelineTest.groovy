package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService
import com.transferwise.autotransfer.tasks.DepositEventPrecondition
import com.transferwise.balance.api.event.DepositEvent
import spock.lang.Specification

class ExcessMoneyTransferPipelineTest extends Specification {

    ExcessMoneyTransferPipeline excessMoneyTransferPipeline

    def setup() {
        excessMoneyTransferPipeline = new ExcessMoneyTransferPipeline(Mock(ExcessMoneyConditionService))
    }

    def "excess money transfer checks the profile country"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessMoneyTransferPipeline.process(depositEvent, UUID.randomUUID())
        then:
            1 *  excessMoneyTransferPipeline.excessMoneyConditionService.isSingaporeProfile(depositEvent.getProfileId())
    }
}
