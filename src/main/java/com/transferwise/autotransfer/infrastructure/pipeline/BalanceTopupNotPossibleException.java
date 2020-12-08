package com.transferwise.autotransfer.infrastructure.pipeline;

public class BalanceTopupNotPossibleException extends RuntimeException {
	public BalanceTopupNotPossibleException(String reason) {
		super(reason);
	}
}
