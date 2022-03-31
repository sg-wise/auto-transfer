package com.transferwise.autotransfer.infrastructure;

import com.transferwise.autotransfer.tasks.processor.IncidentRefundTaskProcessor;
import com.transferwise.fx.payment.SiteCurrency;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jmx.export.annotation.ManagedOperation;
import org.springframework.jmx.export.annotation.ManagedResource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;

@Controller
@ManagedResource("com.transferwise.autotransfer:name=IncidentHandlerJmx")
public class IncidentHandlerJmx {

    @Autowired
    private IncidentRefundTaskProcessor incidentRefundTaskProcessor;

    @PreAuthorize("hasRole('ROLE_DIRECT_DEBIT_DEV')")
    @ManagedOperation
    public String createRefundTransfer(Long profileId, Double amount, String currency) {
        incidentRefundTaskProcessor.trigger(profileId, BigDecimal.valueOf(amount), SiteCurrency.valueOf(currency));
        return "OK";
    }
}
