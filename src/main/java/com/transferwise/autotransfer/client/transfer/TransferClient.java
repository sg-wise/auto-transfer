package com.transferwise.autotransfer.client.transfer;

import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.ninjas.interfaces.Recipient;

public interface TransferClient {
	String DEFAULT_TRANSFER_PURPOSE_PRIVATE_RCPT = "MONEY_TO_FAMILY";
	String DEFAULT_TRANSFER_PURPOSE_BUSINESS_RCPT = "P0101";
	Long createTransfer(QuoteClient.QuoteResponse quoteResponse, Recipient recipient,
	                    Long userId);
}
