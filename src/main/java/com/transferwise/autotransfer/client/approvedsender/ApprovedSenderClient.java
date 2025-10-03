package com.transferwise.autotransfer.client.approvedsender;

import lombok.NonNull;

public interface ApprovedSenderClient {
	Boolean saveApprovedSender(@NonNull Long transactionId, @NonNull Long transferId, Long reviewerId, String reviewerBoId);
}
