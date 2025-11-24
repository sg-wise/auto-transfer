package com.transferwise.autotransfer.client.bss;

import com.transferwise.autotransfer.model.BankTransactionVirtualAccountId;

import java.util.Optional;

class FakeBssClient implements BssClient {

    @Override
    public Optional<String> getReference(Long bankTransactionId) {
        return Optional.empty();
    }

    @Override
    public Optional<BankTransactionVirtualAccountId> getVirtualAccountId(Long bankTransactionId) {
        return Optional.empty();
    }
}
