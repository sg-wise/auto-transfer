package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.model.holdlimitexceeded.CompleteHoldLimitRemediationCommandDto;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod;
import org.springframework.stereotype.Service;

import java.util.List;

import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod.EXCESS_MONEY_ACCOUNT;
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod.ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT;
import static com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitRemediationMethod.REFUND_TO_SENDER;

@Service
public class CompleteHoldLimitRemediationCommandValidator {
    private static final List<HoldLimitRemediationMethod> METHODS_WHERE_PAYMENT_ID_REQUIRED = List.of(REFUND_TO_SENDER);
    private static final List<HoldLimitRemediationMethod> METHODS_WHERE_RECIPIENT_ID_REQUIRED = List.of(ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT, EXCESS_MONEY_ACCOUNT);

    public void execute(CompleteHoldLimitRemediationCommandDto command) {
        if (METHODS_WHERE_PAYMENT_ID_REQUIRED.contains(command.holdLimitRemediationMethod()) && command.paymentId() == null) {
            throw new RuntimeException("Payment ID is required for " + command.holdLimitRemediationMethod().name());
        } else if (METHODS_WHERE_RECIPIENT_ID_REQUIRED.contains(command.holdLimitRemediationMethod()) && command.recipientId() == null) {
            throw new RuntimeException("Recipient ID is required for " + command.holdLimitRemediationMethod().name());
        }
    }
}
