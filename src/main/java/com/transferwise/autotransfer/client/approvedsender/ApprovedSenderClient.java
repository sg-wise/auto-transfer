package com.transferwise.autotransfer.client.approvedsender;

import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import jakarta.annotation.Nonnull;

public interface ApprovedSenderClient {

	Boolean saveApprovedSender(@Nonnull Long transactionId, @Nonnull Long transferId, @Nonnull Actor.BackofficeActor reviewer);
}
