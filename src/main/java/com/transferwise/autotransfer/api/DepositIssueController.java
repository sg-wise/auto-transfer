package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.config.security.policy.backoffice.TransferDepositIssueEditPolicy;
import com.transferwise.autotransfer.config.security.policy.service.LinkingPolicy;
import com.transferwise.autotransfer.config.security.policy.service.SelfServicePolicy;
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline;
import com.transferwise.autotransfer.model.DepositIssueParams;
import com.transferwise.autotransfer.util.SecurityUtil;
import com.transferwise.linking.constant.DepositIssueType;
import com.transferwise.linking.constant.SenderIdentificationMethod;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.wise.common.security.CaseUnauthorizedException;
import com.wise.common.security.RequestContext;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import com.wise.common.security.oauth.interfaces.CaseBasedValidator;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping(path = {"/deposit-issues"})
@AllArgsConstructor
public class DepositIssueController {

	private final DepositIssueTransferPipeline pipelineProcessor;
	private final CaseBasedValidator caseBasedValidator;

	@SecurityPolicy(anyOf = {
			@AllOf(TransferDepositIssueEditPolicy.class),
			@AllOf(SelfServicePolicy.class)
	})
	@PostMapping(path="/", consumes = "application/json")
	public ResponseEntity<?> submitDepositIssue(RequestContext context, @RequestBody DepositIssueParams params)
			throws CaseUnauthorizedException {
		validateParameters(params);
		// Case Based Authorisation: backoffice agents must have the sender profile assigned to one of their cases.
		// No-op for service callers. Must run outside the try block so denials surface as 403, not 400.
		caseBasedValidator.authorizeForProfile(context, String.valueOf(params.getSenderProfileId()));
		try {
			pipelineProcessor.process(params, 0L, SecurityUtil.getActor(context));
			return ResponseEntity.ok("Transfer created successfully");
		} catch (Exception e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getLocalizedMessage()));
		}
	}

	@SecurityPolicy(anyOf = {
			@AllOf(SelfServicePolicy.class),
			@AllOf(LinkingPolicy.class)
	})
	@PostMapping(path="/eligible", consumes = "application/json")
	public ResponseEntity<?> eligibleToSubmit(@RequestBody DepositIssueFoundEvent event) {
		try {
			pipelineProcessor.eligibleBalanceRecipientForAutoTransfer(DepositIssueParams.from(event));
			return ResponseEntity.ok("Profile is eligible for auto transfer with balance");
		} catch (Exception e) {
			return ResponseEntity.badRequest().body(Map.of("message", e.getLocalizedMessage()));
		}
	}

	private void validateParameters(DepositIssueParams params) {
		// Required by the pipeline, and a null profile id would be treated as exempt by the CBA check.
		if (params.getSenderProfileId() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "senderProfileId is required");
		}
		if (params.getIdentifiedBy() != SenderIdentificationMethod.MANUAL
            && params.getIssueType() != DepositIssueType.BALANCE_FALLBACK){
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Type: " + params.getIdentifiedBy() + " is not supported");
		}
	}
}
