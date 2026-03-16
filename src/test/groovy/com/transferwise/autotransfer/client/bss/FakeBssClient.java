package com.transferwise.autotransfer.client.bss;

import com.transferwise.autotransfer.model.BankTransactionAccountNumber;

import java.util.Optional;

class FakeBssClient implements BssClient {

    @Override
    public Optional<String> getReference(Long bankTransactionId) {
        return Optional.empty();
    }

    @Override
    public Optional<BankTransactionAccountNumber> getCreditorAccountNumber(Long bankTransactionId) {
        return Optional.empty();
    }

    @Override
    public Optional<String> getSource(Long bankTransactionId) {
        return Optional.empty();
    }
}
