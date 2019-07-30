package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import lombok.AllArgsConstructor;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"/depositIssues", "/deposit-issues"})
@AllArgsConstructor
@Secured("ROLE_OPS_ACTIVITY_OWNER")
public class DepositIssueController {

	private final DepositIssueTransferPipeline pipelineProcessor;

	@PostMapping(path="/", consumes = "application/json")
	public String submitDepositIssue(@RequestBody DepositIssueFoundEvent event) {
		if (event.getIdentifiedBy() != SenderIdentificationMethod.MANUAL) {
			return "FAILURE - type:" + event.getIdentifiedBy() + " is not supported";
		}
		try {
			pipelineProcessor.process(event, event.getEventId());
			return "Transfer created successfully";
		} catch (Exception e) {
			return "FAILURE - " + e.getMessage();
		}
	}

}
