package com.transferwise.autotransfer.transferestimates.service.jpn;

import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

@Service
public class JpnType1Service {
    public boolean isJpnType1Event(TransferStateChangeEvent event) {
        if (event.getTransferSnapshot() != null && !CollectionUtils.isEmpty(event.getTransferSnapshot()
            .getAttributes())) {
            return event.getTransferSnapshot()
                .getAttributes()
                .stream()
                .anyMatch(attribute -> TransferAttributeType.LICENSE_TYPE.name()
                    .equals(attribute.getType()) && TransferAttributeValue.JP_TYPE_1.name()
                    .equals(attribute.getValue()));
        }
        return false;
    }
}
