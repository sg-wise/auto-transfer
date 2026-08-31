package com.transferwise.autotransfer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Payload stored in the TW task for India in-person KYC deferred top-up setup.
 *
 * <p>Serialized to JSON and persisted as the task data. The
 * {@link com.transferwise.autotransfer.tasks.processor.IndiaInPersonKycDeferredTopupSetupTaskProcessor}
 * deserializes this to execute the asynchronous transfer setup.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IndiaInPersonKycDeferredTopupSetupCommand {

    private Long profileId;
    private String sourceCurrency;
    private String targetCurrency;
    private BigDecimal targetAmount;
    private UUID endToEndId;
}
