package com.transferwise.autotransfer.model;

import com.transferwise.linking.constant.DepositIssueType;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
//This needs to be compatible with com.transferwise.linking.event.DepositIssueFoundEvent for backward compatibility.
public class DepositIssueParams {

  public UUID eventId;
  private Long bankTransactionId;
  private Long transferId;
  private String currency;
  private Double amount;
  private Long senderProfileId;
  private DepositIssueType issueType;
  private SenderIdentificationMethod identifiedBy;
  private Boolean createSenderAccount;
  private Long bankAccountId;
  private Boolean isAutoRefundable;
  private Boolean shouldRefundDirectly;
  @Builder.Default
  private Boolean linkAsLossRefund = false;

  public static DepositIssueParams from(DepositIssueFoundEvent event) {
    return DepositIssueParams.builder()
        .eventId(event.getEventId())
        .bankTransactionId(event.getBankTransactionId())
        .transferId(event.getTransferId())
        .currency(event.getCurrency())
        .amount(event.getAmount())
        .senderProfileId(event.getSenderProfileId())
        .issueType(event.getIssueType())
        .identifiedBy(event.getIdentifiedBy())
        .createSenderAccount(event.getCreateSenderAccount())
        .bankAccountId(event.getBankAccountId())
        .isAutoRefundable(event.getIsAutoRefundable())
        .shouldRefundDirectly(event.getShouldRefundDirectly())
        .build();
  }
}
