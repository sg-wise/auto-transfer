package com.transferwise.autotransfer.client.balancebackoffice;

import com.transferwise.autotransfer.client.ClientException;
import lombok.extern.slf4j.Slf4j;

public class BalanceBackofficeClientException extends ClientException {
  private static final String BALANCE_BACKOFFICE_CLIENT = "BALANCE_BACKOFFICE_CLIENT";

  public BalanceBackofficeClientException(Throwable t) {
    super(t);
    this.clientName = BALANCE_BACKOFFICE_CLIENT;
    this.originatorException = t;
  }
}
