package com.transferwise.autotransfer.model;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.Map;


@Data
@AllArgsConstructor
public class CreateReceiveOnlyAccountRequest {
    @NotNull
    String name;

    @NotNull
    String currency;

    @NotNull
    String accountDetailsType;

    @NotNull
    Map<String, String> details;
}
