package com.transferwise.autotransfer.util;

import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.balance.interfaces.vo.ChannelValue;
import java.util.Collections;
import java.util.stream.Collectors;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.experimental.UtilityClass;
import org.apache.commons.lang3.StringUtils;

import java.util.Map;
import java.util.Optional;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.DEPOSIT_CHANNEL_TRANSFER;
import static java.util.Map.entry;

@UtilityClass
public class BorderlessDepositUtil {

    private static final Map<String, Map<String, AmountLimit>> AMOUNT_LIMIT_CONFIGURATION = Map.ofEntries(
        entry(Country.IN.countryISO3code(), Map.ofEntries(
            entry(SiteCurrency.USD.name(), new AmountLimit(5.0, 29000.0)),
            entry(SiteCurrency.GBP.name(), new AmountLimit(5.0, 21600.0)),
            entry(SiteCurrency.EUR.name(), new AmountLimit(5.0, 25500.0)),
            entry(SiteCurrency.AUD.name(), new AmountLimit(10.0, 45300.0)),
            entry(SiteCurrency.CAD.name(), new AmountLimit(10.0, 40100.0)),
            entry(SiteCurrency.NZD.name(), new AmountLimit(10.0, 48900.0)),
            entry(SiteCurrency.SGD.name(), new AmountLimit(10.0, 37800.0)),
            entry(SiteCurrency.HUF.name(), new AmountLimit(2000.0, 10295000.0))
            ))
    );

    private static final Map<String, Double> MICRO_DEPOSIT_LIMIT_OVERRIDE = Map.ofEntries(
            Map.entry(SiteCurrency.USD.name(), 1.0),
            Map.entry(SiteCurrency.GBP.name(), 1.0),
            Map.entry(SiteCurrency.EUR.name(), 1.0),
            Map.entry(SiteCurrency.CAD.name(), 1.0),
            Map.entry(SiteCurrency.AUD.name(), 1.0)
    );

    public static Optional<Long> getTransferIdFromDepositEvent(DepositEvent depositEvent) {
        return Optional.of(depositEvent.getChannel())
            .filter(ch -> DEPOSIT_CHANNEL_TRANSFER.equals(ch.getName()))
            .map(ChannelValue::getReferenceId)
            .map(StringUtils::trimToNull)
            .map(Long::parseLong);
    }

    public static boolean transferContainsAttribute(TransferDto transferDto, TransferAttributeDto transferAttribute) {
        var transferAttributes = getTransferAttributesFromTransferDto(transferDto);
        return transferAttributes.containsKey(transferAttribute.getType()) &&
            transferAttributes.get(transferAttribute.getType()).equals(transferAttribute.getValue());
    }

    private static Map<String, String> getTransferAttributesFromTransferDto(TransferDto transferDto) {
        if (transferDto.getAttributes() == null) {
            return Collections.emptyMap();
        }

        return transferDto.getAttributes().stream()
            .collect(Collectors.toMap(TransferAttributeDto::getType, TransferAttributeDto::getValue, (c1, c2) -> c1));
    }

    public static Optional<AmountLimit> getAmountConfiguration(String currency, Country profileCountry) {
        // Using target currency as that accurately denotes balance's currency rather than source which can be a different currency
        if (!AMOUNT_LIMIT_CONFIGURATION.containsKey(profileCountry.countryISO3code()) ||
            !AMOUNT_LIMIT_CONFIGURATION.get(profileCountry.countryISO3code()).containsKey(currency)) {
            return Optional.empty();
        }
        return Optional.of(AMOUNT_LIMIT_CONFIGURATION.get(profileCountry.countryISO3code()).get(currency));
    }

    public static Optional<AmountLimit> getAmountConfiguration(AmountLimitResponse amountLimitResponse, String targetCurrency) {
        Optional<AmountLimit> amountLimitConfiguration;
        if (amountLimitResponse == null || !amountLimitResponse.isSuccessful()) {
            amountLimitConfiguration = getAmountConfiguration(targetCurrency, Country.IN);
        } else {
            amountLimitConfiguration = Optional.of(new BorderlessDepositUtil.AmountLimit(amountLimitResponse.getMinAmountLimit(), amountLimitResponse.getMaxAmountLimit()));
        }
        return amountLimitConfiguration;
    }

    public static boolean isAllowedForMicroDeposit(String currency, Double amount) {
        if (MICRO_DEPOSIT_LIMIT_OVERRIDE.containsKey(currency)) {
            return amount < MICRO_DEPOSIT_LIMIT_OVERRIDE.get(currency);
        }
        return false;
    }

    @Data
    @RequiredArgsConstructor
    public static class AmountLimit {
        private final double minAmountLimit;
        private final double maxAmountLimit;
    }
}
