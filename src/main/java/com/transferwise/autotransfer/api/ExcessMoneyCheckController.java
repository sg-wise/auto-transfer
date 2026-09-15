package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.config.GetMoneyHeld;
import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.backoffice.TransferExcessMoneyViewPolicy;
import com.transferwise.autotransfer.config.security.policy.service.ApiPartnerOrchestratorPolicy;
import com.transferwise.autotransfer.config.security.policy.service.AsiaGatewayPolicy;
import com.transferwise.autotransfer.config.security.policy.service.CriticalCommsPolicy;
import com.transferwise.autotransfer.config.security.policy.service.CumulativeLimitServicePolicy;
import com.transferwise.autotransfer.config.security.policy.service.MmRuleExecutorPolicy;
import com.transferwise.autotransfer.config.security.policy.service.NotificationServicePolicy;
import com.transferwise.autotransfer.config.security.policy.service.PublicTransferPolicy;
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.DepositLimit;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.model.MoneyHeldLimit;
import com.transferwise.autotransfer.util.SecurityUtil;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.vo.MoneyValue;
import com.wise.common.security.RequestContext;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;

import java.util.Optional;
import java.util.UUID;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = {"excess-money"})
@Slf4j
public class ExcessMoneyCheckController {
    @Autowired
    private ExcessMoneyCheckPipeline excessMoneyCheckPipeline;
    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;
    @Autowired
    private GetMoneyHeld getMoneyHeld;

    @SecurityPolicy(anyOf = {
        @AllOf(TransferExcessMoneyViewPolicy.class),
        @AllOf(SouthEastAsiaDevPolicy.class)
    })
    @PostMapping(path = "manual/check/excessmoney", consumes = "application/json")
    public String triggerExcessMoneyCheck(@RequestBody ExcessMoneyCheckCommand checkCommand, RequestContext context) {
        try {
            var actor = SecurityUtil.getActor(context);
            String caller = context.getCredentials().getPrincipal().toString();
            log.info("ExcessMoneyCheckPipeline triggered via API by {} for profile {}, actor {}", caller, checkCommand.profileId(), actor);
            excessMoneyCheckPipeline.process(checkCommand.profileId(),
                checkCommand.excessMoneyCheckCurrency(),
                checkCommand.excessMoneyCheckTime(),
                UUID.randomUUID(),
                checkCommand.shouldDeactivateImmediately());
            return "SUCCESS";
        } catch (Exception e) {
            log.error("Error while processing ExcessMoneyCheckPipeline", e);
            return "FAILURE";
        }
    }

    // Removed engineer access to this endpoint, we should not be withdrawing excess money from profiles manually on behalf of customers
    @SecurityPolicy(AsiaGatewayPolicy.class)
    @PostMapping(path = "/transfer", consumes = "application/json")
    public HttpStatus transfer(@RequestBody ExcessMoneyAccountModel model) {
        try {
            excessMoneyTransferService.scheduleExcessMoneyTransferTask(model.getUserProfileId(), model.getRecipientId());
        } catch (Exception exception) {
            log.error("Excess Money Transfer for {} failed due to {}", model.getUserProfileId(), exception.getMessage());
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }

        return HttpStatus.OK;
    }

    @SecurityPolicy(anyOf = {
        @AllOf(AsiaGatewayPolicy.class),
        @AllOf(CumulativeLimitServicePolicy.class),
        @AllOf(NotificationServicePolicy.class),
        @AllOf(CriticalCommsPolicy.class),
        @AllOf(MmRuleExecutorPolicy.class)
    })
    @GetMapping(path = "/profiles/{profileId}/money-held")
    public ResponseEntity<MoneyHeldLimitDto> getHoldLimitForProfile(@PathVariable("profileId") Long profileId, @RequestParam(value = "includeMoneyHeldInCash", required = false, defaultValue = "false") boolean includeMoneyHeldInCash) {
        Optional<MoneyHeldLimit> moneyHeld = getMoneyHeld.getMoneyHeld(profileId, includeMoneyHeldInCash);
        if (moneyHeld.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        MoneyValue moneyHeldInCash = moneyHeld.get().moneyHeldInCash().isPresent() ? moneyHeld.get().moneyHeldInCash().get() : null;
        MoneyHeldLimitDto response = new MoneyHeldLimitDto(moneyHeldInCash, moneyHeld.get().limitAmount());
        return ResponseEntity.ok(response);
    }

    @SecurityPolicy(anyOf = {
        @AllOf(ApiPartnerOrchestratorPolicy.class),
        @AllOf(PublicTransferPolicy.class)
    })
    @GetMapping(path = "/profiles/{profileId}/deposit-limit")
    public ResponseEntity<DepositLimitDto> getDepositLimitForProfile(@PathVariable("profileId") Long profileId,
                                                                     @RequestParam(value = "currency", required = false) SiteCurrency currency) {

        Optional<DepositLimit> depositLimit = getMoneyHeld.getRemainingMoney(profileId, currency);

        if (depositLimit.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        MoneyValue remainingContribution = depositLimit.get().remainingContribution();
        DepositLimitDto response = new DepositLimitDto(remainingContribution, depositLimit.get().limitAmount());
        return ResponseEntity.ok(response);
    }
}
