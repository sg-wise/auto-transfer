package com.transferwise.autotransfer.infrastructure.pipeline

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel
import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService
import com.transferwise.autotransfer.model.ExcessMoney
import com.transferwise.autotransfer.model.ExcessMoneyTransfer
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.autotransfer.utils.TestObjectMapper
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.ITasksService
import com.transferwise.tasks.TaskDataSerializer
import com.wise.balance.interfaces.vo.MoneyValue
import spock.lang.Specification

import static com.transferwise.autotransfer.factory.EventFactory.aExcessMoneyTransferCheckEvent
import static com.transferwise.autotransfer.infrastructure.service.ExcessMoneyMockRules.getDefaultTestRuleForSingapore

class ExcessMoneyTransferCheckPipelineTest extends Specification {
    
    ExcessMoneyTransferCheckPipeline excessMoneyTransferCheckPipeline
    
    def setup() {
        excessMoneyTransferCheckPipeline = new ExcessMoneyTransferCheckPipeline(
                Mock(ExcessMoneyTransferService),
                Mock(ITasksService),
                new TaskDataSerializer(objectMapper: TestObjectMapper.instance)
        )
    }

    def "excessMoneyTransferCheckPipeline skips profiles without excess money"() {
        given:
            def event = aExcessMoneyTransferCheckEvent()
        when:
            excessMoneyTransferCheckPipeline.process(event.getExcessMoneyTransferId(),
                    event.getExcessMoneyProfileId(),
                    event.getEventTriggerCurrency())
        then:
            1 * excessMoneyTransferCheckPipeline.excessMoneyTransferService.getExcessMoneyTransfer(event.getExcessMoneyProfileId(), event.getEventTriggerCurrency()) >> Optional.empty()
            0 * excessMoneyTransferCheckPipeline.tasksService.addTask(_)
    }

    def "excessMoneyTransferCheckPipeline creates EXCESS_MONEY_TRANSFER_FAILED task for profiles with excess money"() {
        given:
            def event = aExcessMoneyTransferCheckEvent()
            Long recipientId = 10L
            ExcessMoneyAccountModel excessMoneyAccountModel = new ExcessMoneyAccountModel(
                    userProfileId: event.getExcessMoneyProfileId(),
                    recipientId: recipientId)
            ExcessMoneyTransfer excessMoneyTransfer = new ExcessMoneyTransfer(
                    new ExcessMoney(getDefaultTestRuleForSingapore(), new MoneyValue(BigDecimal.TEN, SiteCurrency.EUR), new MoneyValue(BigDecimal.TEN, SiteCurrency.SGD), ProfileFactory.aProfileWithProperties([id: event.getExcessMoneyProfileId()])),
                    excessMoneyAccountModel,
                    recipientId)
        when:
            excessMoneyTransferCheckPipeline.process(event.getExcessMoneyTransferId(),
                    event.getExcessMoneyProfileId(),
                    event.getEventTriggerCurrency())
        then:
            1 * excessMoneyTransferCheckPipeline.excessMoneyTransferService.getExcessMoneyTransfer(event.getExcessMoneyProfileId(), event.getEventTriggerCurrency()) >> Optional.of(excessMoneyTransfer)
            1 * excessMoneyTransferCheckPipeline.tasksService.addTask({ task -> task.getType().equals(TaskType.EXCESS_MONEY_TRANSFER_FAILED.name()) }) 
    }
}
