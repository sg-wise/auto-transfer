package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
@RequiredArgsConstructor
public class HongKongReceiveOnlyProfileHandler implements ReceiveOnlyProfileHandler {

    private static final Set<TransferAttribute> DEFAULT_TRANSFER_ATTRIBUTES = Set.of(
        new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(), TransferAttributeValue.FORBIDDEN.name()),
        new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(), TransferAttributeValue.RECEIVE_HKD_TRANSFER.name())
    );

    // Ensures that the customer will always receive at least this much after fees. Otherwise, reject the payment.
    private static final BigDecimal MIN_RECEIVED_AMOUNT_HKD = BigDecimal.ONE;
    private static final BorderlessDepositUtil.AmountLimit AMOUNT_ALLOWED = new BorderlessDepositUtil.AmountLimit(0, Double.POSITIVE_INFINITY);
    private static final BorderlessDepositUtil.AmountLimit AMOUNT_NOT_ALLOWED = new BorderlessDepositUtil.AmountLimit(0, 0);
    private static final String BALANCE_PAY_IN_OPTION = "BALANCE";

    private final ReceiveOnlyAccountService receiveOnlyAccountService;
    private final AccountDetailsClient accountDetailsClient;
    private final QuoteClient quoteClient;
    @Qualifier("cached")
    private final ProfileClient profileClient;

    @Override
    public boolean handlesProfile(Profile profile) {
        return receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profile.getId())
            .filter(mapping -> SiteCurrency.HKD.name().equals(mapping.getCcy()))
            .isPresent();
    }

    @Override
    public Account getPayoutRecipient(Profile profile) {
        return receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(profile.getId())
            .map(it -> accountDetailsClient.getAccount(it.getRecipientId()))
            .orElseThrow();
    }

    @Override
    public Set<TransferAttribute> getAdditionalTransferAttributes(Profile profile) {
        return DEFAULT_TRANSFER_ATTRIBUTES;
    }

    @Override
    public String getPaymentReference(DepositEvent depositEvent) {
        return "";
    }

    @Override
    public Optional<BorderlessDepositUtil.AmountLimit> getDepositAmountLimits(DepositEvent depositEvent, TransferDto depositTransfer) {
        var mapping = receiveOnlyAccountService.getReceiveOnlyBankAccountMappingForProfile(depositEvent.getProfileId()).orElseThrow();
        var profile = profileClient.getProfileById(depositEvent.getProfileId());
        var depositAmount = depositEvent.getTarget().getAmount();

        var response = quoteClient.newQuoteWithRecipient(
            depositAmount.getCurrency(),
            SiteCurrency.valueOf(mapping.getCcy()),
            depositAmount.getValue(),
            profile,
            mapping.getRecipientId(),
            null,
            QuoteClient.ConfigurationOverrides.noOverrides()
        );

        logQuoteResponse(depositEvent, response);

        var isDepositAmountAllowed = response.getPaymentOptions().stream()
            .filter(paymentOptionResponse -> BALANCE_PAY_IN_OPTION.equals(paymentOptionResponse.getPayIn()))
            .filter(paymentOptionResponse -> !paymentOptionResponse.isDisabled())
            .anyMatch(paymentOptionResponse -> paymentOptionResponse.getTargetAmount().compareTo(MIN_RECEIVED_AMOUNT_HKD) >= 0);

        // It is somewhat difficult for us to know the exact range allowed for each currency unless we know the pricing structure.
        // Hence, we're returning a range that will either always or never cover the deposit amount.
        // We should refactor the framework such that we're only required to return true/false instead of precise ranges.
        return isDepositAmountAllowed
            ? Optional.of(AMOUNT_ALLOWED)
            : Optional.of(AMOUNT_NOT_ALLOWED);
    }

    @Override
    public void postRefundTransfer(DepositEvent depositEvent, TransferDto depositTransfer, ReceiveOnlyDepositProcessor.ProcessingEventType processingEventType) {
        log.info("Refunded a rHKD deposit for profile {} due to {}", depositEvent.getProfileId(), processingEventType);
    }

    private void logQuoteResponse(DepositEvent depositEvent, QuoteClient.QuoteResponse quoteResponse) {
        var balancePaymentOption = quoteResponse.getPaymentOptions().stream()
            .filter(paymentOption -> BALANCE_PAY_IN_OPTION.equals(paymentOption.getPayIn()))
            .findAny();

        balancePaymentOption.ifPresentOrElse(
            option -> log.info("Balance pay-in for profile {}, amount {}, target value {}", depositEvent.getProfileId(), depositEvent.getTarget().getAmount(), option.getTargetAmount()),
            () -> log.warn("No balance pay-in option available for profile {}, amount {}", depositEvent.getProfileId(), depositEvent.getTarget().getAmount())
        );
    }

}
