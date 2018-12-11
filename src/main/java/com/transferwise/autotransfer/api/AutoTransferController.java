package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.infrastructure.pipeline.AutoTransferPipeline;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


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

}
