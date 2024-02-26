package com.transferwise.autotransfer.transferestimates.utils

import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferAttributeDto
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferStateChangeEvent
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.LICENSE_TYPE
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.JP_TYPE_1

class TransferEstimatesUtils {

    static TransferStateChangeEvent aTransferStateChangeEventForType1Transfer(long profileId = 100,
                                                                              RequestStateName transferState = RequestStateName.RECEIVED) {
        aTransferStateChangeEvent(aTransferDto(1L, transferState,
            List.of(aTransferAttributeDto(LICENSE_TYPE, JP_TYPE_1)), profileId));
    }
}
