package com.transferwise.autotransfer.client.balance;

import com.transferwise.autotransfer.client.config.FeignClientConfiguration;
import org.springframework.cloud.openfeign.FeignClient;

@FeignClient(value = "balance", configuration = FeignClientConfiguration.class)
public interface FeignBalanceClient extends com.transferwise.balance.api.client.FeignBalanceClient {
}
