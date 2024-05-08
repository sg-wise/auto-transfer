package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.config.security.policy.service.SelfServicePolicy;
import com.transferwise.autotransfer.infrastructure.service.AutoTransferService;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"/v1"})
@RequiredArgsConstructor
public class AutoTransferController {

    private final AutoTransferService autoTransferService;

    @SecurityPolicy(SelfServicePolicy.class)
    @PostMapping(path = "/transfers/{transferId}/resume")
    public ResponseEntity<Void> resumeTransfer(@PathVariable("transferId") Long transferId) {
        autoTransferService.addResumeTransferTask(transferId);
        return ResponseEntity.ok().build();
    }
}
