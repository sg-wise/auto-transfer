package com.transferwise.autotransfer.transferestimates.processor.transferstatechange;

import com.transferwise.transfer.api.TransferStateChangeEvent;

public interface ITransferStateChangeEventProcessor {
    boolean handles(TransferStateChangeEvent transferStateChangeEvent);

    String getTaskType(TransferStateChangeEvent transferStateChangeEvent);
}
