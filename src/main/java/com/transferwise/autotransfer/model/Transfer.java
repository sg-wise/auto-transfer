package com.transferwise.autotransfer.model;

import lombok.Builder;
import lombok.Data;
import lombok.ToString;

@Data
@Builder
public final class Transfer {
    private final Long id;
    private final Long profileId;
    private final String state;
    @ToString.Exclude
    private final String payinSessionId;
}
