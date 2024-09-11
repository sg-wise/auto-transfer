package com.transferwise.autotransfer.client.accountdetails;

import com.transferwise.account.interfaces.ErrorResponse;
import lombok.Getter;

@Getter
public class ErrorResponseException extends IllegalArgumentException {
    private final ErrorResponse errorResponse;

    public ErrorResponseException(ErrorResponse errorResponse) {
        super(errorResponse.getErrors().get(0).getCode());
        this.errorResponse = errorResponse;
    }
}
