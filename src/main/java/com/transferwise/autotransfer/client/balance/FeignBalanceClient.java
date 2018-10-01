package com.transferwise.autotransfer.client.balance;

import com.transferwise.autotransfer.config.security.FeignJwtClientConfiguration;
import org.springframework.cloud.openfeign.FeignClient;

@FeignClient(value = "balance", configuration = FeignJwtClientConfiguration.class, primary = false)
public interface FeignBalanceClient extends com.transferwise.balance.api.client.FeignBalanceClient {
}
