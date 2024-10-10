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
import com.wise.common.security.RequestContext;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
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

	@SecurityPolicy(anyOf = {
			@AllOf(TransferDepositIssueEditPolicy.class),
			@AllOf(SelfServicePolicy.class)
	})
	@PostMapping(path="/", consumes = "application/json")
	public ResponseEntity<?> submitDepositIssue(RequestContext context, @RequestBody DepositIssueParams params) {
        validateParameters(params);
		try {
			pipelineProcessor.process(params, 0L, SecurityUtil.getActorId(context));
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
		if (params.getIdentifiedBy() != SenderIdentificationMethod.MANUAL
            && params.getIssueType() != DepositIssueType.BALANCE_FALLBACK){
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Type: " + params.getIdentifiedBy() + " is not supported");
		}
	}
}
