package com.transferwise.autotransfer.infrastructure.pipeline;

public class ExcessMoneyTransferFailedException extends RuntimeException {
  public ExcessMoneyTransferFailedException(String reason) {
    super(reason);
  }
}
