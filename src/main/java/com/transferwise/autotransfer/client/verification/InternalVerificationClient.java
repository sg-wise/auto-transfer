package com.transferwise.autotransfer.client.verification;

import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeCommand;
import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeResult;
import reactor.core.publisher.Mono;

public interface InternalVerificationClient {
    Mono<SaveTransferPurposeResult> updateTransferPurpose(SaveTransferPurposeCommand command);
}
