package com.transferwise.autotransfer.client.bss;

import com.transferwise.autotransfer.model.BankTransactionVirtualAccountId;

import java.util.Optional;

public interface BssClient {

    Optional<String> getReference(Long bankTransactionId);

    Optional<BankTransactionVirtualAccountId> getVirtualAccountId(Long bankTransactionId);
}
