package com.transferwise.autotransfer.infrastructure.service.alipayplus;

import java.math.BigDecimal;

public record AlipayPlusPartialRefundRequest(
    Long profileId,
    BigDecimal refundAmount,
    String refundCurrency,
    String refundRequestId,
    String merchantName
) {}
