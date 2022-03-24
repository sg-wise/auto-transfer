package com.transferwise.autotransfer.factory

import com.transferwise.autotransfer.client.quote.QuoteClient
import com.transferwise.balance.api.vo.MoneyValue

class QuoteResponseFactory {
    static QuoteClient.QuoteResponse aQuoteResponse(String quoteUuid, Long profileId, MoneyValue source, MoneyValue target, BigDecimal fee) {
        return new QuoteClient.QuoteResponse(
                id: quoteUuid,
                profile: profileId,
                paymentOptions: [
                        new QuoteClient.PaymentOptionResponse(
                                disabled: false,
                                payIn: "BALANCE",
                                payOut: "BANK_TRANSFER",
                                sourceAmount: source.getValue(),
                                sourceCurrency: source.getCurrency(),
                                targetAmount: target.getValue(),
                                targetCurrency: target.getCurrency(),
                                fee: new QuoteClient.FeeResponse(fee)
                        )
                ]
        )
    }
}
