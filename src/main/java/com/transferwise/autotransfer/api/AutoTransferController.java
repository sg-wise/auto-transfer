package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.balance.api.vo.MoneyValue;
import com.transferwise.fx.payment.SiteCurrency;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;


@RestController
@RequestMapping(path = {"autoTransfer", "auto-transfer"})
public class AutoTransferController {

	@Autowired
	@Qualifier("balance_deposit_pipeline")
	private AutoTransferPipeline pipelineProcessor;

	@GetMapping(path = "ping")
	public String ping() {
		return "Pong";
	}

	@RequestMapping("/")
	public String index() {
		return "Greetings from Auto Transfer Service!";
	}

	@RequestMapping("/createTestDeposit") //TODO: For local testing : Remove later
	public String createTestDeposit(@RequestParam("profileId") Long profileId) {
		DepositEvent event = new DepositEvent();
		event.setAmount(new MoneyValue(BigDecimal.TEN, SiteCurrency.GBP));
		event.setProfileId(profileId);
		pipelineProcessor.process(event);
		return "DONE";
	}
}
