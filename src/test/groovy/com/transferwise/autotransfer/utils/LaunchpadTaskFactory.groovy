package com.transferwise.autotransfer.utils

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask
import java.math.BigDecimal
import java.time.Instant

class LaunchpadTaskFactory {

    static aLaunchpadTask(Long launchpadTaskId, Long profileId, Long balanceReservationId, Instant createdAt, Instant updatedAt, Instant closedAt) {
        return LaunchpadTask.builder().id(launchpadTaskId)
            .profileId(profileId)
            .balanceReservationId(balanceReservationId)
            .createdAt(createdAt)
            .updatedAt(updatedAt)
            .closedAt(closedAt)
            .build()
    }

    static aNewLaunchpadTask(Long launchpadTaskId, Long profileId, Long balanceReservationId, Instant createdAt) {
        return aLaunchpadTask(launchpadTaskId, profileId, balanceReservationId, createdAt, createdAt, null)
    }

    static aLaunchpadTaskWithCurrencyAndAmount(Long launchpadTaskId, Long profileId, Long balanceReservationId, Instant createdAt, String currency, BigDecimal amount) {
        return LaunchpadTask.builder().id(launchpadTaskId)
            .profileId(profileId)
            .balanceReservationId(balanceReservationId)
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .closedAt(null)
            .currency(currency)
            .amount(amount)
            .build()
    }
}
