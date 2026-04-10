package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.persistence.model.AlipayPlusPartialRefund;
import com.transferwise.autotransfer.persistence.repository.AlipayPlusPartialRefundRepository;
import com.transferwise.autotransfer.service.messaging.domain.actor.Actor;
import com.transferwise.autotransfer.service.messaging.linking.AsyncLinkingClient;
import com.transferwise.autotransfer.service.messaging.transfer.AsyncTransferClient;
import com.transferwise.bankstatements.events.TransactionCreatedV2;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AlipayPlusRefundLinkingEventHandler {

    public static final String ACTOR = "apac-partners";
    public static final String PARTIAL_REFUND_SUFFIX = "_PARTIAL_REFUND";

    private final AlipayPlusPartialRefundRepository alipayPlusPartialRefundRepository;
    private final AsyncLinkingClient asyncLinkingClient;
    private final AsyncTransferClient asyncTransferClient;

    // The mapping is guaranteed to exist because apac-partners calls auto-transfer (which saves the mapping)
    // before importing BSS transactions (which triggers this event).
    @Transactional(rollbackFor = {Exception.class})
    public void handle(TransactionCreatedV2 event) {
        log.info("Processing TransactionCreatedV2 for Alipay+ refund linking: id={}, bankTransactionId={}",
            event.getId(), event.getBankTransactionId());

        var refundRequestId = extractRefundRequestId(event.getExternalReference());

        alipayPlusPartialRefundRepository.findByRefundRequestId(refundRequestId)
            .ifPresentOrElse(
                mapping -> linkAndCancel(mapping, event),
                () -> log.warn("No AlipayPlusPartialRefund mapping found for refundRequestId='{}', skipping linking", refundRequestId)
            );
    }

    private void linkAndCancel(AlipayPlusPartialRefund mapping, TransactionCreatedV2 event) {
        log.info("Linking Alipay+ refund: bankTransactionId={} -> refundTransferId={}, amount={} {}",
            event.getId(), mapping.getRefundTransferId(), event.getAmount(), event.getCurrency());

        asyncLinkingClient.publishCreateLinksCommand(
            mapping.getRefundTransferId(),
            event.getId(),
            event.getCurrency(),
            event.getAmount().doubleValue(),
            "Alipay+ partial refund receive link",
            Actor.ServiceActor.create(),
            true
        );

        asyncTransferClient.publishCancelInitiatedEvent(mapping.getRefundTransferId(), ACTOR);
        log.info("Published CancelInitiatedEvent for TRANSACTION_REFUND transfer {}", mapping.getRefundTransferId());
    }

    private String extractRefundRequestId(String externalReference) {
        return externalReference.substring(0, externalReference.length() - PARTIAL_REFUND_SUFFIX.length());
    }
}
