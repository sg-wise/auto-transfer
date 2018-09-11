package com.transferwise.autotransfer.client.balance;


import com.transferwise.autotransfer.client.config.ClientConfiguration;
import org.springframework.cloud.openfeign.FeignClient;

@FeignClient(value = "balance", configuration = ClientConfiguration.class)
public interface FeignBalanceClient extends com.transferwise.balance.api.client.FeignBalanceClient {
}
