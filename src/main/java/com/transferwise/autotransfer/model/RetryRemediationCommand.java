package com.transferwise.autotransfer.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Command for retrying hold limit remediation via tw-tasks.
 * <p>
 * Contains the breach ID that needs to be remediated.
 * Used by HoldLimitRemediationTaskHandlingConfiguration.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RetryRemediationCommand {
    private Long breachId;
}