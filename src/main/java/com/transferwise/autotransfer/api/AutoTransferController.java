package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import com.transferwise.balance.api.event.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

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
		return "Hello " + SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
	}

	@RequestMapping("/")
	public String index() {
		return "Greetings from Auto Transfer Service!";
	}

	// to be removed soon
	@PostMapping(path = "manual/transfer", consumes = "application/json")
	public String deposit(@RequestBody DepositEvent event) {
		try {
			pipelineProcessor.process(event, UUID.randomUUID(), null);
			return "SUCCESS";
		} catch (Exception e) {
			log.error("Error while processing pipeline e{}", e);
			return "FAILURE";
		}
	}

}
