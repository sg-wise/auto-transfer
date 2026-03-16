package com.transferwise.autotransfer.client.bss;

import com.transferwise.autotransfer.model.BankTransactionAccountNumber;

import java.util.Optional;

public interface BssClient {

    Optional<String> getReference(Long bankTransactionId);

    Optional<BankTransactionAccountNumber> getCreditorAccountNumber(Long bankTransactionId);

    Optional<String> getSource(Long bankTransactionId);
}