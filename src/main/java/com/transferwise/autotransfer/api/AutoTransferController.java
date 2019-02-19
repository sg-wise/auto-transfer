package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.balance.api.event.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;


@RestController
@RequestMapping(path = {"autoTransfer", "auto-transfer"})
@Slf4j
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

	// to be removed soon
	@PostMapping(path = "manual/transfer", consumes = "application/json")
	public String deposit(@RequestBody DepositEvent event) {
		try {
			pipelineProcessor.process(event, UUID.randomUUID());
			return "SUCCESS";
		} catch (Exception e) {
			log.error("Error while processing pipeline e{}", e);
			return "FAILURE";
		}
	}

}
