package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.client.balance.CachedRestBalanceClient;
import com.transferwise.autotransfer.client.profile.CachedRestProfileClient;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DepositEventPrecondition extends EventPrecondition {

	@Autowired
	CachedRestBalanceClient balanceClient;
	@Autowired
	CachedRestProfileClient profileClient;

	public boolean satisfied(DepositEvent event) {

		Profile profile = profileClient.getProfileById(event.getProfileId());

		if(profile != null) {
			Country countryForProfile = Country.valueOf(profile.getAddress().getCountryIso2Code().toUpperCase());
			if(!balanceClient.isCountryReceiveOnlyEligible(countryForProfile)) {
				return false;
			}
		}

		return true;
	}
}
