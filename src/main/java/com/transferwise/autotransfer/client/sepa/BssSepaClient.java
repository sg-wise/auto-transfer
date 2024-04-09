package com.transferwise.autotransfer.client.sepa;

import com.transferwise.autotransfer.client.bss.BssTransactionHelper;
import com.transferwise.bankstatements.client.IBankTransactionsClient;
import com.transferwise.bss.grpc.transaction.BankTransactions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class BssSepaClient implements SepaClient {

    private static final String AUTO_RETURN_METADATA_KEY = "shouldAutoReturn";

    private final IBankTransactionsClient bankTransactionsClient;
    private final BssTransactionHelper transactionHelper;

    @Override
    public boolean isAutomaticReturn(Long bankTransactionId) {
        try {
            BankTransactions.BankTransaction transaction = bankTransactionsClient.findById(bankTransactionId);

            var metadata = transactionHelper.parseMetadataDataField(transaction);
            if (metadata.isEmpty()) {
                return false;
            }

            return metadata
                .map(node -> node.get(AUTO_RETURN_METADATA_KEY))
                .filter(field -> !field.isNull())
                .map(field -> field.asBoolean(false))
                .orElse(false);

        } catch (Exception e) {
            log.error("Failed to fetch BSS trx for {} due to {}", bankTransactionId, e.getMessage());
            return false;
        }
    }
}
