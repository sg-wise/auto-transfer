package com.transferwise.autotransfer.transferestimates.processor.transferstatechange;

import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.transfer.api.TransferStateChangeEvent;

public interface ITransferStateChangeEventProcessor {
    boolean handlesTransferStateChangeEvent(TransferStateChangeEvent transferStateChangeEvent);

    TaskType getTaskType(TransferStateChangeEvent transferStateChangeEvent);
}
