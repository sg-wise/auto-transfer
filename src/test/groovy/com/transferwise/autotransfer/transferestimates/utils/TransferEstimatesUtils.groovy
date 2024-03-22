package com.transferwise.autotransfer.transferestimates.utils

import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferAttributeDto
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferDto
import static com.transferwise.autotransfer.integration.TestFixtures.aTransferStateChangeEvent
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.LICENSE_TYPE
import static com.transferwise.transfer.api.entity.enums.TransferAttributeValue.JP_TYPE_1

class TransferEstimatesUtils {

    static TransferStateChangeEvent aTransferStateChangeEventWithLicenseTypeAttribute(long profileId = 100,
                                                                                      long transferId = 1,
                                                                                      RequestStateName transferState = RequestStateName.RECEIVED,
                                                                                      TransferAttributeValue licenseTypeAttributeValue = JP_TYPE_1) {
        if (licenseTypeAttributeValue == null) {
            return aTransferStateChangeEventWithoutAttributes(profileId, transferId, transferState)
        }
        return aTransferStateChangeEventWithTransferAttributes(profileId, transferId, transferState,
            List.of(aTransferAttributeDto(LICENSE_TYPE, licenseTypeAttributeValue)))
    }

    static TransferStateChangeEvent aTransferStateChangeEventWithoutAttributes(long profileId = 100,
                                                                               long transferId = 1,
                                                                               RequestStateName transferState = RequestStateName.RECEIVED) {
        return aTransferStateChangeEventWithTransferAttributes(profileId, transferId, transferState,
            List.of());
    }


    static TransferStateChangeEvent aTransferStateChangeEventWithTransferAttributes(long profileId = 100,
                                                                                    long transferId = 1,
                                                                                    RequestStateName transferState = RequestStateName.RECEIVED,
                                                                                    List attributes = null) {
        TransferStateChangeEvent event = aTransferStateChangeEvent(aTransferDto(transferId, transferState,
            attributes, profileId));
        event.eventTime = Date.from(ClockHolder.getClock().instant());
        return event;
    }
}
