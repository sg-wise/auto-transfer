package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;

@Slf4j
@UtilityClass
public class ReceiveOnlyUtil {
    public Optional<Long> getTransferIdFromDepositEvent(DepositEvent depositEvent) {
        if (!"TRANSFER".equals(depositEvent.getChannel().getName())) {
            log.info("Deposit event channel: {} is not TRANSFER", depositEvent.getChannel().getName());
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(depositEvent.getChannel().getReferenceId(), 10));
        } catch (RuntimeException e) {
            log.error("Deposit event channel reference: {} is not a number", depositEvent.getChannel().getReferenceId());
            return Optional.empty();
        }
    }
}
