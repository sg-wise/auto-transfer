package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
public class ExcessMoneyTransferPipeline implements AutoTransferPipeline<StepEvent> {

    private final ExcessMoneyConditionService excessMoneyConditionService;

    public ExcessMoneyTransferPipeline(ExcessMoneyConditionService excessMoneyConditionService) {
        this.excessMoneyConditionService = excessMoneyConditionService;
    }

    @Override
    public void process(StepEvent event, UUID transferId) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, transferId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID transferId) {
        if (!excessMoneyConditionService.isSingaporeProfile(event.getProfileId()))
            return;

        log.info("[EXCESS MONEY] Received event for transfer " + transferId + " and profile " + event.getProfileId());
    }
}
