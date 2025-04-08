package com.transferwise.autotransfer.model;

import com.wise.balance.interfaces.vo.MoneyValue;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

import java.util.Optional;

@Builder
public record MoneyHeldLimit(
    Optional<MoneyValue> moneyHeldInCash,
    @NotNull MoneyValue limitAmount
) {}
