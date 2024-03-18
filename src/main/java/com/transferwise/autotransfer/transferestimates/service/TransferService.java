package com.transferwise.autotransfer.transferestimates.service;

import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import org.springframework.stereotype.Service;

@Service
public class TransferService {
    public boolean isTransferStateChangingTo(TransferStateChangeEvent event,
                                             RequestStateName requestStateName) {
        return requestStateName.name()
            .equals(event.getNewState());
    }
}
