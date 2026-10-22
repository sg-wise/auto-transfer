package com.transferwise.autotransfer.tasks;

import lombok.experimental.UtilityClass;

@UtilityClass
public class KafkaTopics {
    public static final String BALANCE_DEPOSIT_EVENT_TOPIC = "balance.transactionStep.v2.deposit";
    public static final String BALANCE_WITHDRAWAL_EVENT_TOPIC = "balance.transactionStep.v2.withdrawal";
    public static final String AUTO_TRANSFER_OUT_TRANSFER_CREATED = "AutoTransfer.out.transferCreated";
    public static final String TRANSFER_STATE_CHANGE = "TransferService.transferStateChange";
    public final String BSS_TRANSACTION_READY_TO_BE_LINKED = "BankStatementsService.TransactionReadyToBeLinked";
    public final String PROFILE_UPDATED = "ProfileService.profileUpdated";
    public static final String INVESTMENT_STATE_CHANGE = "balance.investments.invested.balance.investment.state.change";
    public static final String LIMIT_CHANGED_EVENT = "MMRuleExecutor.out.limitChangedEvent";
    public static final String BALANCE_RESERVATION_RELEASE_EVENT_TOPIC = "balance.transactionStep.v2.reservationRelease";
    public static final String BALANCE_MONEY_MOVED_EVENT_TOPIC = "balance.transactionStep.v2.movement";
    public static final String AUTO_TRANSFER_OUT_HOLD_LIMIT_BREACH_UPDATE = "AutoTransfer.out.HoldLimitBreachUpdate";
    public static final String AUTO_TRANSFER_OUT_HOLD_LIMIT_ACTION_COMPLETED = "AutoTransfer.out.HoldLimitActionCompleted";
    public static final String AUTO_TRANSFER_OUT_FET_LINKABLE_DEPOSIT_CREATED = "AutoTransfer.out.FetLinkableDepositCreated";
}
