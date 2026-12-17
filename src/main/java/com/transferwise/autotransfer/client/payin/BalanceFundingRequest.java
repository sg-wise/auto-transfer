package com.transferwise.autotransfer.client.payin;

import lombok.Builder;
import lombok.Data;
import org.springframework.lang.Nullable;

@Data
@Builder
public final class BalanceFundingRequest {
  private final Long transferId;
  private final Long profileId;
  @Nullable
  private final String payinSessionId;
}
