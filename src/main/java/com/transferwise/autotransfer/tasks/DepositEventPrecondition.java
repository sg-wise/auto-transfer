package com.transferwise.autotransfer.tasks;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class DepositEventPrecondition extends EventPrecondition {
	BalanceClient balanceClient;
	ExcessMoneyConditionService excessMoneyConditionService;

	@Autowired
	public DepositEventPrecondition(@Qualifier("cached") BalanceClient balanceClient, ExcessMoneyConditionService excessMoneyConditionService) {
		this.balanceClient = balanceClient;
		this.excessMoneyConditionService = excessMoneyConditionService;
	}

	public TaskType getTaskType(DepositEvent event) {
		if (event.getProfileId() == null) {
			log.debug("Missing profile id");
			return TaskType.NONE;
		}

		// Check if it's a Singapore profile
		try {
			if (excessMoneyConditionService.isSingaporeProfile(event.getProfileId()))
				return TaskType.EXCESS_MONEY_TRANSFER;
		} catch(Exception e) {
			log.info("Unable to get profile for profile {} because of {} and {}",
					event.getProfileId(),
					e.getLocalizedMessage(),
					e.getStackTrace());
			return TaskType.NONE;
		}

		// Check if it's a receive only profile
		try {
			if (balanceClient.isProfileReceiveOnlyEligible(event.getProfileId()))
				return TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION;
		} catch(Exception e) {
			log.info("Unable to get account type from balance for profile:{} because of {} and {}", event.getProfileId()
				,e.getLocalizedMessage(), e.getStackTrace());
			// We persist if we fail to have information to satisfy precondition
			return TaskType.RECEIVE_ONLY_DEPOSIT_TRANSACTION;
		}

		log.debug("Not a receive_only or Singapore balance profile:{}", event.getProfileId());
		return TaskType.NONE;
	}
}
