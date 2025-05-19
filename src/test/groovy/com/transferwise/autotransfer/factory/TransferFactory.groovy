package com.transferwise.autotransfer.factory

import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.entity.TransferAttributeDto
import com.transferwise.transfer.api.entity.TransferDto
import com.transferwise.transfer.api.entity.enums.TransferAttributeType
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue

class TransferFactory {

    static TransferDto aTransfer(String quoteId = "quote-1", sourceCcy = SiteCurrency.GBP.name(), targetCcy = SiteCurrency.USD.name(), targetAccount = 1L, transferAttributes = null, originalRecipient = null, externalReferences = Set.of()) {
        new TransferDto(
            id: 1,
            sourceCurrency: sourceCcy,
            targetCurrency: targetCcy,
            invoiceValue: 123.45,
            targetValue: 123.45,
            state: RequestStateName.TRANSFERRED,
            profileId: targetAccount,
            attributes: transferAttributes,
            quoteUuid: quoteId,
            originalRecipient: originalRecipient,
            externalReferences: externalReferences
        )
    }

    static TransferAttributeDto aTransferAttribute(String type = TransferAttributeType.INITIATION_FLOW.name(), String value = TransferAttributeValue.FEATURE_CHARGE.name()) {
        new TransferAttributeDto(type: type, value: value)
    }

    static TransferAttributeDto featureChargeTransferAttribute() {
        aTransferAttribute(TransferAttributeType.INITIATION_FLOW.name(), TransferAttributeValue.FEATURE_CHARGE.name())
    }

    static TransferAttributeDto balanceDepositTransferAttribute() {
        aTransferAttribute(TransferAttributeType.INITIATION_FLOW.name(), TransferAttributeValue.BALANCE_DEPOSIT.name())
    }
}
