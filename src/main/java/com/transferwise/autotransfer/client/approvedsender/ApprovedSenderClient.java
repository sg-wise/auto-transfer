package com.transferwise.autotransfer.client.approvedsender;

public interface ApprovedSenderClient {
	Boolean saveApprovedSender(Long transactionId, Long transferId, Long reviewerId);
}
