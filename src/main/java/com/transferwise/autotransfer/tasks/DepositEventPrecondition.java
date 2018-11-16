package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.balance.api.event.DepositEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class DepositEventPrecondition extends EventPrecondition {
	BalanceClient balanceClient;

	@Autowired
	public DepositEventPrecondition(@Qualifier("cached") BalanceClient balanceClient) {
		this.balanceClient = balanceClient;
	}

	public boolean satisfied(DepositEvent event) {
		try {
				if (!balanceClient.isProfileReceiveOnlyEligible(event.getProfileId())) {
					return false;
				}
		} finally {
			// We persist if we fail to have information to satisfy precondition
			return true;
		}
	}
}
