package com.transferwise.autotransfer.api;


import com.transferwise.autotransfer.client.asiagateway.ExcessMoneyAccountModel;
import com.transferwise.autotransfer.infrastructure.pipeline.ExcessMoneyCheckPipeline;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyTransferService;
import com.transferwise.autotransfer.model.Permissions;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(path = {"excess-money"})
@Slf4j
public class ExcessMoneyCheckController {
    @Autowired
    private ExcessMoneyCheckPipeline excessMoneyCheckPipeline;
    @Autowired
    private ExcessMoneyTransferService excessMoneyTransferService;

    @Secured(Permissions.ROLE_TRANSFER_EXCESS_MONEY_VIEW)
    @PostMapping(path = "manual/check/excessmoney", consumes = "application/json")
    public String deposit(@RequestBody DepositEvent event) {
        try {
            String caller = SecurityContextHolder.getContext().getAuthentication().getPrincipal().toString();
            log.info("ExcessMoneyCheckPipeline triggered via API by {} for profile {}", caller, event.getProfileId());
            excessMoneyCheckPipeline.process(event, UUID.randomUUID(), 0L);
            return "SUCCESS";
        } catch (Exception e) {
            log.error("Error while processing ExcessMoneyCheckPipeline", e);
            return "FAILURE";
        }
    }

    @Secured({Permissions.ROLE_TRUSTED_CLIENT, Permissions.ROLE_SOUTHEAST_ASIA_DEV})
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
}
