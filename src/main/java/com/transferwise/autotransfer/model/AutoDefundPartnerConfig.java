package com.transferwise.autotransfer.model;

import java.math.BigDecimal;
import java.util.Map;
import lombok.Builder;
import lombok.NonNull;
import org.springframework.scheduling.support.CronExpression;

@Builder
public record AutoDefundPartnerConfig(@NonNull String partnerId,
                                      @NonNull Long profileId,
                                      @NonNull Map<Long, Long> balanceIdToRecipientId,
                                      @NonNull Map<Long, BigDecimal> balanceIdToDefundThreshold,
                                      @NonNull Map<Long, String> balanceIdToDefundCron
) {
    public AutoDefundPartnerConfig {
        for (Map.Entry<Long, String> entry : balanceIdToDefundCron.entrySet()) {
            Long balanceId = entry.getKey();
            String cronExpression = entry.getValue();
            if (!CronExpression.isValidExpression(cronExpression)) {
                throw new IllegalArgumentException("Invalid cron expression for balanceId " + balanceId + ": " + cronExpression);
            }
        }
    }
}
