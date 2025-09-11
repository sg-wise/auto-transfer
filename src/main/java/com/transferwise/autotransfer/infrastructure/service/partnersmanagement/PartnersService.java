package com.transferwise.autotransfer.infrastructure.service.partnersmanagement;

import static com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersManagementKey.ITEM_KEY_AUTO_DEFUNDING_ENABLED;
import static com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersManagementKey.ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON;
import static com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersManagementKey.ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID;
import static com.transferwise.autotransfer.infrastructure.service.partnersmanagement.PartnersManagementKey.ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig;
import com.transferwise.t4b.partnersmanagement.client.core.PartnersManagementConfigStore;
import com.transferwise.t4b.partnersmanagement.client.core.domain.ConfigItem;
import com.transferwise.t4b.partnersmanagement.client.core.domain.Partner;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PartnersService {

    private final PartnersManagementConfigStore configStore;
    private final ObjectMapper objectMapper;

    public List<AutoDefundPartnerConfig> getAutoDefundPartners() {
        return configStore.getPartnersByConfigKeyAndValue(ITEM_KEY_AUTO_DEFUNDING_ENABLED, Boolean.TRUE.toString()).stream()
            .map(this::mapAutoDefundPartner)
            .filter(Optional::isPresent)
            .map(Optional::get)
            .toList();
    }

    private Optional<AutoDefundPartnerConfig> mapAutoDefundPartner(Partner p) {
        String partnerId = p.getPartnerId();

        Map<Long, Long> balanceIdToRecipientId = getBalanceIdToRecipientIdMap(p, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID);
        Map<Long, BigDecimal> balanceIdToDefundThreshold = getBalanceIdToDefundThresholdMap(p, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD);
        Map<Long, String> balanceIdToDefundCron = getBalanceIdToDefundCronMap(p, ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON);

        if (!balanceIdToRecipientId.isEmpty() && !balanceIdToDefundThreshold.isEmpty() && !balanceIdToDefundCron.isEmpty()) {
            return Optional.of(AutoDefundPartnerConfig.builder()
                .partnerId(partnerId)
                .balanceIdToRecipientId(balanceIdToRecipientId)
                .balanceIdToDefundThreshold(balanceIdToDefundThreshold)
                .balanceIdToDefundCron(balanceIdToDefundCron)
                .build());
        } else {
            log.error("partner's auto-defund configuration is incomplete. partnerId: {}", partnerId);
            return Optional.empty();
        }
    }

    private Optional<String> getSingleConfigValue(Partner p, String key) {
        Optional<Set<String>> configValues = p.getConfigItems().stream()
            .filter(item -> key.equals(item.getKey()))
            .findFirst()
            .map(ConfigItem::getValues);

        if (configValues.isEmpty() || configValues.get().isEmpty()) {
            return Optional.empty();
        }

        Set<String> values = configValues.get();
        if (values.size() != 1) {
            log.warn("Expected exactly one config value for key {} on partner {}, found {}", key, p.getPartnerId(), values.size());
            return Optional.empty();
        }

        return Optional.of(values.iterator().next());
    }

    private <T> Map<Long, T> parseJsonToLongMap(String jsonString, TypeReference<Map<Long, T>> typeRef, String errorContext, String partnerId) {
        try {
            return objectMapper.readValue(jsonString, typeRef);
        } catch (IOException e) {
            log.error("Error parsing {} config for partner {}", errorContext, partnerId, e);
            return Map.of();
        }
    }

    private Map<Long, Long> getBalanceIdToRecipientIdMap(Partner p, String key) {
        Optional<String> jsonString = getSingleConfigValue(p, key);

        if (jsonString.isEmpty()) {
            return Map.of();
        }

        return parseJsonToLongMap(jsonString.get(), new TypeReference<>() {
        }, "balance ID to recipient ID map", p.getPartnerId());
    }

    private Map<Long, BigDecimal> getBalanceIdToDefundThresholdMap(Partner p, String key) {
        Optional<String> jsonString = getSingleConfigValue(p, key);

        if (jsonString.isEmpty()) {
            return Map.of();
        }

        return parseJsonToLongMap(jsonString.get(), new TypeReference<>() {
        }, "balance ID to defund threshold map", p.getPartnerId());
    }

    private Map<Long, String> getBalanceIdToDefundCronMap(Partner p, String key) {
        Optional<String> jsonString = getSingleConfigValue(p, key);

        if (jsonString.isEmpty()) {
            return Map.of();
        }

        return parseJsonToLongMap(jsonString.get(), new TypeReference<>() {
        }, "balance ID to defund cron map", p.getPartnerId());
    }
}
