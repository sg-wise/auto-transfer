package com.transferwise.autotransfer.model.grouplimit;

import jakarta.validation.constraints.NotNull;

public record ProfileGroupExcessFundCommand(@NotNull Long profileId) {
}
