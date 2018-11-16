package com.transferwise.autotransfer.client.balance;

public interface BalanceClient {
	boolean isProfileReceiveOnlyEligible(Long profileId);
}
