package com.transferwise.autotransfer.api.holdlimitexceeded.exception;

import com.transferwise.autotransfer.api.holdlimitexceeded.PublicHoldLimitBreachController;
import com.transferwise.autotransfer.api.holdlimit.HoldLimitController;
import com.wise.api.contracts.error.handlers.GlobalExceptionHandler;
import com.wise.api.contracts.error.handlers.ValidationConstraintMapper;
import com.wise.api.contracts.error.handlers.exceptions.converter.ErrorResponseExceptionConverterRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.web.bind.annotation.ControllerAdvice;

@ControllerAdvice(assignableTypes = {PublicHoldLimitBreachController.class, HoldLimitController.class})
public class PublicHoldLimitBreachExceptionHandler extends GlobalExceptionHandler {

    public PublicHoldLimitBreachExceptionHandler(
            ValidationConstraintMapper validationConstraintMapper,
            ErrorResponseExceptionConverterRegistry exceptionConverterRegistry,
            MeterRegistry meterRegistry
    ) {
        super(validationConstraintMapper, exceptionConverterRegistry, meterRegistry);
    }
}
