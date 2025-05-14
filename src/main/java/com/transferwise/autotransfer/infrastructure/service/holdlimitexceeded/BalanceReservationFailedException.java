package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

public class BalanceReservationFailedException extends RuntimeException {
    public BalanceReservationFailedException(String message) {
        super(message);
    }

}
