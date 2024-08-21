package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.MitigatorPolicy;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.RequiredArgsConstructor;
import org.checkerframework.checker.units.qual.A;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(path = {"/v1/receive-only/{profileId}/"})
@RequiredArgsConstructor
@SecurityPolicy(anyOf = {
    @AllOf(SouthEastAsiaDevPolicy.class),
    @AllOf(MitigatorPolicy.class)
})
public class ProfileReceiveOnlyAccountController {

    private final ReceiveOnlyAccountService receiveOnlyAccountService;

    @PostMapping(path = "account", consumes = "application/json")
    public ResponseEntity createReceiveOnlyAccount(@PathVariable("profileId") Long profileId,
                                                   @RequestBody CreateReceiveOnlyAccountRequest request) {
        try {
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request);
            return ResponseEntity.status(HttpStatus.CREATED).build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @GetMapping(path = "account")
    public ResponseEntity getReceiveOnlyAccount(@PathVariable("profileId") Long profileId) {
        try {
            return receiveOnlyAccountService
                .getReceiveOnlyBankAccountMappingForProfile(profileId)
                .map(a -> ResponseEntity.status(HttpStatus.OK).body(a))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).build());

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PostMapping(path = "{recipientId}/deactivate", consumes = "application/json")
    public ResponseEntity deactivateReceiveOnlyAccount(@PathVariable("profileId") Long profileId,
                                                   @PathVariable("recipientId") Long recipientId) {
        try {
            ProfileReceiveOnlyAccount account = receiveOnlyAccountService.deactivateReceiveOnlyBankAccountMappingForProfile(profileId, recipientId);
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(account);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
