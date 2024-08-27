package com.transferwise.autotransfer.receiveonly.service;

import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountError;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class ReceiveOnlyAccountValidationException extends RuntimeException {
    private final CreateReceiveOnlyAccountError error;
}
