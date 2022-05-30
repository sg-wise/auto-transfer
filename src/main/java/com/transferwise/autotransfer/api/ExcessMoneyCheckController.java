package com.transferwise.autotransfer.api;


import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.model.Permissions;
import com.transferwise.balance.api.event.v2.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(path = {"excess-money"})
@Slf4j
@Secured(Permissions.ROLE_TRANSFER_EXCESS_MONEY_VIEW)
public class ExcessMoneyCheckController {

	@Autowired
	private ExcessMoneyCheckPipeline excessMoneyCheckPipeline;

	@RequestMapping("/")
	public String index() {
		String caller = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
		return String.format("Hello %s. This is a response from ExcessMoneyCheckController", caller);
	}

	@PostMapping(path = "manual/check/excessmoney", consumes = "application/json")
	public String deposit(@RequestBody DepositEvent event) {
		try {
			String caller = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
			log.info("ExcessMoneyCheckPipeline triggered via API by {} for profile {}", caller, event.getProfileId());
			excessMoneyCheckPipeline.process(event, UUID.randomUUID(), 0L);
			return "SUCCESS";
		} catch (Exception e) {
			log.error("Error while processing ExcessMoneyCheckPipeline", e);
			return "FAILURE";
		}
	}
}
