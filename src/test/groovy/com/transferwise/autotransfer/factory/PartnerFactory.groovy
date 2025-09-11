package com.transferwise.autotransfer.factory

import com.transferwise.autotransfer.model.AutoDefundPartnerConfig
import java.math.BigDecimal

class PartnerFactory {
    
    static AutoDefundPartnerConfig anAutoDefundPartnerConfig() {
        return anAutoDefundPartnerConfig("partner-123")
    }
    
    static AutoDefundPartnerConfig anAutoDefundPartnerConfig(String partnerId) {
        return AutoDefundPartnerConfig.builder()
                .partnerId(partnerId)
                .balanceIdToRecipientId([12345L: 67890L])
                .balanceIdToDefundThreshold([12345L: new BigDecimal("1000.00")])
                .balanceIdToDefundCron([12345L: "0 0 * * *"])
                .build()
    }
}