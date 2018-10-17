package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient;
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class DepositEventPrecondition extends EventPrecondition {
	BalanceClient balanceClient;
	ProfileClient profileClient;

	@Autowired
	public DepositEventPrecondition(@Qualifier("cached") BalanceClient balanceClient,
	                                @Qualifier("cached") ProfileClient profileClient) {
		this.balanceClient = balanceClient;
		this.profileClient = profileClient;
	}

	public boolean satisfied(DepositEvent event) {
		try {
			Profile profile = profileClient.getProfileById(event.getProfileId());

			if (profile != null) {
				Country countryForProfile = Country.valueOf(profile.getAddress().getCountryIso2Code().toUpperCase());
				if (!balanceClient.isCountryReceiveOnlyEligible(countryForProfile)) {
					return false;
				}
			}
		} finally {
			// We persist if we fail to have information to satisfy precondition
			return true;
		}
	}
}
