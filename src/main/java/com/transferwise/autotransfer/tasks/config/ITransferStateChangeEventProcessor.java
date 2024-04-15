package com.transferwise.autotransfer.tasks.config;

import com.transferwise.transfer.api.TransferStateChangeEvent;

public interface ITransferStateChangeEventProcessor {
    boolean handlesTransferStateChangeEvent(TransferStateChangeEvent transferStateChangeEvent);

    TaskParams getTaskParams(TransferStateChangeEvent transferStateChangeEvent);
}
