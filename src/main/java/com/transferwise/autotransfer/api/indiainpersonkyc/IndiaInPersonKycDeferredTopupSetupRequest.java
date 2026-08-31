package com.transferwise.autotransfer.api.indiainpersonkyc;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Request DTO for the India in-person KYC deferred top-up setup API.
 *
 * <p>Accepted from {@code inr-orchestrator} to initiate a deferred top-up auto-transfer
 * for profiles undergoing in-person (offline) KYC in India.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IndiaInPersonKycDeferredTopupSetupRequest {

    /**
     * The profile ID of the customer undergoing in-person KYC.
     */
    @NotNull
    private Long profileId;

    /**
     * The source currency for the top-up transfer (e.g. "GBP", "USD").
     */
    @NotNull
    private String sourceCurrency;

    /**
     * The target currency for the top-up transfer (typically "INR").
     */
    @NotNull
    private String targetCurrency;

    /**
     * The target amount for the top-up transfer.
     */
    @NotNull
    @Positive
    private BigDecimal targetAmount;

    /**
     * End-to-end identifier provided by {@code inr-orchestrator}.
     *
     * <p>Used as the TW task ID to guarantee request-level idempotency: repeated calls
     * with the same {@code endToEndId} will not create duplicate tasks.
     */
    @NotNull
    private UUID endToEndId;
}
