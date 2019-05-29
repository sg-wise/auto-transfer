package com.transferwise.autotransfer.service.messaging.linking;

import org.springframework.cloud.stream.annotation.Input;
import org.springframework.messaging.SubscribableChannel;

import static com.transferwise.linking.LinkingServiceMessagingQueue.DEPOSIT_ISSUE_FOUND;

public interface DepositIssueFoundChannels {
    String DepositIssueFoundEvent = DEPOSIT_ISSUE_FOUND;

    @Input(DepositIssueFoundChannels.DepositIssueFoundEvent)
    SubscribableChannel depositIssue();
}
