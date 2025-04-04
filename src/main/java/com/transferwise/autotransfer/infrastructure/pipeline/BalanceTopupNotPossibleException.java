package com.transferwise.autotransfer.infrastructure.pipeline;

public class BalanceTopupNotPossibleException extends Exception {
	public BalanceTopupNotPossibleException(String reason) {
		super(reason);
	}
}
