package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.config.security.policy.service.ApacPartnersPolicy;
import com.transferwise.autotransfer.infrastructure.service.alipayplus.AlipayPlusPartialRefundRequest;
import com.transferwise.autotransfer.infrastructure.service.alipayplus.AlipayPlusPartialRefundResponse;
import com.transferwise.autotransfer.infrastructure.service.alipayplus.AlipayPlusPartialRefundService;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(path = "/v1/alipay-plus")
@RequiredArgsConstructor
public class AlipayPlusPartialRefundController {

    private final AlipayPlusPartialRefundService alipayPlusPartialRefundService;

    @SecurityPolicy(ApacPartnersPolicy.class)
    @PostMapping(path = "/partial-refund", consumes = "application/json", produces = "application/json")
    public ResponseEntity<AlipayPlusPartialRefundResponse> createPartialRefund(
        @Valid @RequestBody AlipayPlusPartialRefundRequest request
    ) {
        log.info("Received Alipay+ partial refund request: refundRequestId={}", request.refundRequestId());
        var response = alipayPlusPartialRefundService.createRefundTransfer(request);
        return ResponseEntity.ok(response);
    }
}
