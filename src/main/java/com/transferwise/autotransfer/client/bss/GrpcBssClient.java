package com.transferwise.autotransfer.client.bss;

import com.transferwise.autotransfer.model.BankTransactionAccountNumber;
import com.transferwise.bankstatements.client.IBankTransactionsClient;
import com.transferwise.bss.grpc.transaction.BankTransactions;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Optional;

@Service
@Slf4j
@AllArgsConstructor
public class GrpcBssClient implements BssClient {

    private final IBankTransactionsClient bankTransactionsClient;

    @Override
    public Optional<String> getReference(Long bankTransactionId) {
        BankTransactions.BankTransaction transaction = bankTransactionsClient.findById(bankTransactionId);
        return StringUtils.isEmpty(transaction.getExternalReference())
            ? Optional.empty()
            : Optional.of(transaction.getExternalReference());
    }

    @Override
    public Optional<BankTransactionAccountNumber> getCreditorAccountNumber(Long bankTransactionId) {
        return Optional.ofNullable(bankTransactionsClient.findById(bankTransactionId))
            .filter(transaction -> StringUtils.hasText(transaction.getCreditorAccountNumber()))
            .map(transaction -> new BankTransactionAccountNumber(transaction.getCreditorAccountNumber()));
    }

    @Override
    public Optional<String> getSource(Long bankTransactionId) {
        BankTransactions.BankTransaction transaction = bankTransactionsClient.findById(bankTransactionId);
        return StringUtils.hasText(transaction.getSource())
            ? Optional.of(transaction.getSource())
            : Optional.empty();
    }
}
