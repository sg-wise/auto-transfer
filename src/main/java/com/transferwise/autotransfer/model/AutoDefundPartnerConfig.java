package com.transferwise.autotransfer.model;

import java.math.BigDecimal;
import java.util.Map;

import lombok.Builder;
import lombok.NonNull;

@Builder
public record AutoDefundPartnerConfig(@NonNull String partnerId,
                                      @NonNull Long profileId,
                                      @NonNull Map<Long, Long> balanceIdToRecipientId,
                                      @NonNull Map<Long, BigDecimal> balanceIdToDefundThreshold,
                                      @NonNull Map<Long, String> balanceIdToDefundCron
) {

}
