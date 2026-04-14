package com.transferwise.autotransfer.infrastructure.service.alipayplus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record AlipayPlusPartialRefundRequest(
    @NotNull Long profileId,
    @NotNull BigDecimal refundAmount,
    @NotBlank String refundCurrency,
    @NotBlank String refundRequestId,
    @NotNull Long recipientId
) {}
