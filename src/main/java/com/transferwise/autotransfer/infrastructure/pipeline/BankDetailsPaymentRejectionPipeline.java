package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.ninjas.NinjasClient;
import com.transferwise.bankdetails.payment.api.event.PaymentStateChangedEvent;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Slf4j
@Component
@AllArgsConstructor
public class BankDetailsPaymentRejectionPipeline {

    private static final String REJECTION_REASONS_DUE_TO_MCA_DEPOSIT_LIMIT_EXCEEDED = "PH_MCA_DEPOSIT_LIMIT_EXCEEDED";

    private final NinjasClient ninjasClient;

    public void process(PaymentStateChangedEvent event) {
        if (shouldAddTagForRejectionReason(event.getReason())) {
            String tagName = event.getReason().toLowerCase();
            Optional<NinjasClient.AddBankTransactionTagResponse> response = ninjasClient.addBankTransactionTag(event.getBankTransactionId(), tagName);

            if (response.isEmpty() || Boolean.FALSE.equals(response.get().getSuccess())) {
                log.error("Unable to add tag: {} on bank transaction: {}", tagName, event.getBankTransactionId());
                throw new RuntimeException("Unable to add tag to bank transaction");
            }

            log.info("added tag: {} on bank transaction: {}", tagName, event.getBankTransactionId());
        }
        // TODO: Implement notification for user that we'll refund the transaction due to limit breach
        // TODO: Implement Auto Refund for this bank transaction
    }

    private boolean shouldAddTagForRejectionReason(String reason) {
        return REJECTION_REASONS_DUE_TO_MCA_DEPOSIT_LIMIT_EXCEEDED.equalsIgnoreCase(reason);
    }
}
