package com.transferwise.autotransfer.model.notification;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Builder
@Data
public class AmountInformationPayload {
	private BigDecimal amount;
	private String currency;
}
