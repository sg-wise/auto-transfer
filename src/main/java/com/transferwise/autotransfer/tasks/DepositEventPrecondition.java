package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.balance.api.event.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class DepositEventPrecondition extends EventPrecondition {
	BalanceClient balanceClient;

	@Autowired
	public DepositEventPrecondition(@Qualifier("cached") BalanceClient balanceClient) {
		this.balanceClient = balanceClient;
	}

	public boolean satisfied(DepositEvent event) {
		try {
				if (event.getProfileId() == null || !balanceClient.isProfileReceiveOnlyEligible(event.getProfileId())) {
					log.debug("Not a receive_only balance profile:{}", event.getProfileId());
					return false;
				}
				return true;
		} catch(Exception e) {
			log.info("Unable to get account type from balance for profile:{} because of {} and ", event.getProfileId()
				,e.getLocalizedMessage(), e.getStackTrace());
			// We persist if we fail to have information to satisfy precondition
			return true;
		}
	}
}
