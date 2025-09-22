package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;

import com.transferwise.autotransfer.model.AutoDefundPartnerConfig;

public record DefundingFlowData(Long balanceId, AutoDefundPartnerConfig partnerConfig) {
}
