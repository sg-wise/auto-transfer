package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@RestController
@RequestMapping(path = {"/deposit-issues"})
@AllArgsConstructor
@Secured("ROLE_OPS_ACTIVITY_OWNER")
public class DepositIssueController {

	private final DepositIssueTransferPipeline pipelineProcessor;

	@PostMapping(path="/", consumes = "application/json")
	public String submitDepositIssue(@RequestBody DepositIssueFoundEvent event) {
		validateParameters(event);
		try {
			pipelineProcessor.process(event, event.getEventId());
			return "Transfer created successfully";
		} catch (Exception e) {
			log.info("Exception: e={} e.getClass={} e.getMessage={}, e.getLocalisedMsg={}", e, e.getClass(), e.getMessage(), e.getLocalizedMessage());
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getLocalizedMessage());
		}
	}

	private void validateParameters(DepositIssueFoundEvent event) {
		if (event.getIdentifiedBy() != SenderIdentificationMethod.MANUAL) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Type: " + event.getIdentifiedBy() + " is not supported");
		}
	}
}
