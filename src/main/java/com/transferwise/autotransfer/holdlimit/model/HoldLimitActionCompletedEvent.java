package com.transferwise.autotransfer.holdlimit.model;

import com.transferwise.fx.payment.SiteCurrency;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record HoldLimitActionCompletedEvent(
    @NotNull UUID eventId,
    @NotNull Long profileId,
    @NotNull UUID taskId,
    @NotNull Instant completedAt,
    @NotNull Action action,
    @NotNull Details details
) {

    public enum Action {
        TRANSFER_FROM_BALANCE_RESERVATION,
        AUTO_CONVERSION,
        REFUND
    }

    public sealed interface Details
        permits TransferFromBalanceReservationCompletedDetails, AutoConversionCompletedDetails, RefundCompletedDetails {
    }

    public record TransferFromBalanceReservationCompletedDetails(
        @NotNull Long recipientId,
        @NotNull Long balanceReservationId,
        @NotNull Long transferId
    ) implements Details {
    }

    public record AutoConversionCompletedDetails(
        @NotNull Long userId,
        @NotNull Long sourceBalanceId,
        @NotNull BigDecimal sourceAmount,
        @NotNull SiteCurrency sourceCurrency,
        @NotNull SiteCurrency targetCurrency,
        @NotNull String quoteId,
        @NotNull Long conversionId,
        String transferId
    ) implements Details {
    }

    public record RefundCompletedDetails(
        @NotNull Long transferIdToRefund,
        @NotNull Long balanceReservationId,
        @NotNull Long withdrawalTransactionId
    ) implements Details {
    }
}
