package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.config.security.policy.backoffice.EastAsiaOpsPolicy;
import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.MitigatorPolicy;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountError;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountResponse;
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountValidationException;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = {"/v1/receive-only/{profileId}/"})
@RequiredArgsConstructor
@SecurityPolicy(anyOf = {
    @AllOf(EastAsiaOpsPolicy.class),
    @AllOf(SouthEastAsiaDevPolicy.class),
    @AllOf(MitigatorPolicy.class)
})
public class ProfileReceiveOnlyAccountController {

    private final ReceiveOnlyAccountService receiveOnlyAccountService;

    @PostMapping(path = "account/{accountId}")
    public ResponseEntity<CreateReceiveOnlyAccountResponse> createReceiveOnlyAccount(@PathVariable Long profileId, @PathVariable Long accountId) {
        try {
            var account = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, accountId);
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                    CreateReceiveOnlyAccountResponse.builder()
                        .account(account)
                        .build()
                );
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                CreateReceiveOnlyAccountResponse.builder()
                    .error(CreateReceiveOnlyAccountError.builder()
                        .message(e.getMessage())
                        .build())
                    .build()
            );
        }
    }

    @PostMapping(path = "account", consumes = "application/json")
    public ResponseEntity<CreateReceiveOnlyAccountResponse> createReceiveOnlyAccount(@PathVariable("profileId") Long profileId,
                                                   @RequestBody CreateReceiveOnlyAccountRequest request) {
        try {
            var account = receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request);
            return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                    CreateReceiveOnlyAccountResponse.builder()
                        .account(account)
                        .build()
                );
        } catch (ReceiveOnlyAccountValidationException e) {
            return ResponseEntity.unprocessableEntity()
                .body(
                    CreateReceiveOnlyAccountResponse.builder()
                        .error(e.getError())
                        .build()
                );
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                CreateReceiveOnlyAccountResponse.builder()
                    .error(CreateReceiveOnlyAccountError.builder()
                        .message(e.getMessage())
                        .build())
                    .build()
            );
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

    @GetMapping(path = "accounts")
    public ResponseEntity<List<ProfileReceiveOnlyAccount>> getAllReceiveOnlyAccounts(@PathVariable("profileId") Long profileId) {
        return ResponseEntity.ok(receiveOnlyAccountService.getAllReceiveOnlyBankAccountMappingsForProfile(profileId));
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
