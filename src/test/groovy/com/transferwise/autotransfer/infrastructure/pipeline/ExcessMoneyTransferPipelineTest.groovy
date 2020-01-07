package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.profile.FakeProfileClient
import com.transferwise.autotransfer.factory.EventFactory
import com.transferwise.balance.api.event.DepositEvent
import spock.lang.Specification

class ExcessMoneyTransferPipelineTest extends Specification {

    ExcessMoneyTransferPipeline excessMoneyTransferPipeline

    def setup() {
        excessMoneyTransferPipeline = new ExcessMoneyTransferPipeline()
        excessMoneyTransferPipeline.profileClient = Mock(FakeProfileClient.class)
    }

    def "excess money transfer pipeline calls profile client"() {
        given:
            DepositEvent depositEvent = EventFactory.aDepositEvent()
        when:
            excessMoneyTransferPipeline.process(depositEvent, UUID.randomUUID())
        then:
            1 * excessMoneyTransferPipeline.profileClient.getProfileById(depositEvent.getProfileId())
    }
}
