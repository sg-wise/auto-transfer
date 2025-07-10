package com.transferwise.autotransfer.model.holdlimitexceeded;

import com.transferwise.fx.payment.SiteCurrency;

public record InvalidExternalAccountDto(Long userId, SiteCurrency currency) {
}
