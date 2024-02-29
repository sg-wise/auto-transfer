package com.transferwise.autotransfer.transferestimates.processor.transferstatechange;

import com.transferwise.transfer.api.TransferStateChangeEvent;

public interface ITransferStateChangeEventProcessor {
    boolean handlesTransferStateChangeEvent(TransferStateChangeEvent transferStateChangeEvent);

    String getTaskType(TransferStateChangeEvent transferStateChangeEvent);
}
