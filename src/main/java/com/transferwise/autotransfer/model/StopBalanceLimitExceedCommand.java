package com.transferwise.autotransfer.model;

import lombok.NonNull;

public record StopBalanceLimitExceedCommand(@NonNull Long profileId) {
}
