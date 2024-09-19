package com.transferwise.autotransfer.receiveonly.tasks;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.account.interfaces.v2.LegalEntityType;
import com.transferwise.account.interfaces.v2.Name;
import com.transferwise.account.interfaces.v2.default_account.DefaultAccountParams;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.AUTO_TRANSFER_PAYMENT_REF;

@Slf4j
@Order(Ordered.LOWEST_PRECEDENCE)
@Component
@RequiredArgsConstructor
public class DefaultReceiveOnlyProfileHandler implements ReceiveOnlyProfileHandler {

    private final AccountDetailsClient accountDetailsClient;
    private final ReceiveOnlyDefaultDepositLimitService depositLimitService;

    private static final Set<TransferAttribute> DEFAULT_TRANSFER_ATTRIBUTES =
        Set.of(new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(), TransferAttributeValue.FORBIDDEN.name()));

    @Override
    public boolean handlesProfile(Profile profile) {
        return true;
    }

    @Override
    public Account getPayoutRecipient(Profile profile) {
        var payoutCurrency = SiteCurrency.findByCode(getProfileAddressCountry(profile).currencyCode());
        return getConfiguredDefaultRecipientForUser(profile.getUserId(), payoutCurrency)
            .orElse(getOrCreateEmptyRecipient(profile, payoutCurrency));
    }

    @Override
    public Set<TransferAttribute> getAdditionalTransferAttributes(Profile profile) {
        return DEFAULT_TRANSFER_ATTRIBUTES;
    }

    @Override
    public String getPaymentReference(DepositEvent depositEvent) {
        return AUTO_TRANSFER_PAYMENT_REF;
    }

    @Override
    public Optional<BorderlessDepositUtil.AmountLimit> getDepositAmountLimits(DepositEvent depositEvent, TransferDto depositTransfer) {
        var currency = SiteCurrency.findByCode(depositTransfer.getTargetCurrency().toUpperCase());
        var min = depositLimitService.getMinAmountLimit(currency);
        var max = depositLimitService.getMaxAmountLimit(currency);

        if (min.isEmpty() || max.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(
            new BorderlessDepositUtil.AmountLimit(min.get(), max.get())
        );
    }

    protected Account getOrCreateEmptyRecipient(Profile profile, SiteCurrency currency) {
        var recipient = new Account();
        var name = new Name();
        name.setFullName("Wise " + currency.getCode());
        recipient.setType(AccountDetailsType.Empty.name());
        recipient.setName(name);
        recipient.setProfileId(profile.getId());
        recipient.setCreatorId(profile.getUserId());
        recipient.setLegalEntityType(LegalEntityType.INSTITUTION);
        recipient.setCountry(getProfileAddressCountry(profile).countryISO2code());
        recipient.setCurrency(currency.getCode());
        recipient.setActive(true);
        return accountDetailsClient.createAccount(recipient);
    }

    protected Optional<Account> getConfiguredDefaultRecipientForUser(Long userId, SiteCurrency currency) {
        return accountDetailsClient.getDefaultAccount(
            DefaultAccountParams.builder()
                .userId(userId)
                .currency(currency)
                .build()
        );
    }

    protected Country getProfileAddressCountry(Profile profile) {
        return Country.findByIsoCode(profile.getAddress().getCountryIso2Code()).orElseThrow();
    }
}
