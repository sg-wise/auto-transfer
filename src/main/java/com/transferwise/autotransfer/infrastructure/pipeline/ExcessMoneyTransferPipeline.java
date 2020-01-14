package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.event.StepEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

@Slf4j
@Component
public class ExcessMoneyTransferPipeline implements AutoTransferPipeline<StepEvent> {

    @Autowired
    private ExcessMoneyConditionService excessMoneyConditionService;

    @Override
    public void process(StepEvent event, UUID transferId) {
        if (event instanceof DepositEvent) {
            processDepositEvent((DepositEvent) event, transferId);
        } else {
            log.error("[EXCESS MONEY] Pipeline cannot process with this type of event");
        }
    }

    public void processDepositEvent(DepositEvent event, UUID uniqueTransferId) {
        MoneyValue excessMoney = excessMoneyConditionService.getSingaporeExcessMoney(
                event.getProfileId(),
                event.getAmount().getCurrency(),
                event.getAvailableBalancesAfter());
        if (excessMoney.getValue().compareTo(BigDecimal.ZERO) <= 0) {
            log.info("[EXCESS MONEY] Balance for profile {} is below the threshold", event.getProfileId());
            return;
        }

        log.info("[EXCESS MONEY] Excess money for profile {} is {} {}",
                event.getProfileId(),
                excessMoney.getValue().toString(),
                excessMoney.getCurrency().getCode());
    }
}
