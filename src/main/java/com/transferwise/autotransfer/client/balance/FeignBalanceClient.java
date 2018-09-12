package com.transferwise.autotransfer.client.balance;

import com.transferwise.autotransfer.client.security.FeignJwtClientConfiguration;
import org.springframework.cloud.openfeign.FeignClient;

@FeignClient(value = "balance", configuration = FeignJwtClientConfiguration.class)
public interface FeignBalanceClient extends com.transferwise.balance.api.client.FeignBalanceClient {
}
