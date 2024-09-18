package com.transferwise.autotransfer.tasks.consumers;

import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.ProfileEvent;
import com.transferwise.profile.interfaces.ProfileUpdatedEvent;
import com.transferwise.tasks.ITasksService.AddTaskRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
@Slf4j
public class ProfileUpdatedEventConsumer extends KafkaToTaskConsumer<ProfileEvent> {

    private static final String PROFILE_UPDATED_EVENT_EXCESS_MONEY_CHECK = "profile_updated_event_excess_money_check";
    private static final String ADDRESS_COUNTRY_PROPERTY_NAME = "address.country";
    private static final List<Country> INTERESTED_ADDRESS_COUNTRY_LIST = List.of(Country.SG, Country.MY, Country.JP);
    private final FeatureServiceClient featureServiceClient;
    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public String getTopicName() {
        return KafkaTopics.PROFILE_UPDATED;
    }

    @Override
    public Class<ProfileEvent> getMessageType() {
        return ProfileEvent.class;
    }

    @Override
    public boolean filterAndTransform(ProfileEvent profileEvent,
        ConsumerRecord<String, String> record, AddTaskRequest taskRequest) {
        if (!(profileEvent instanceof ProfileUpdatedEvent event)) {
            return false;
        }

      if (featureServiceClient.isEnabledForProfile(PROFILE_UPDATED_EVENT_EXCESS_MONEY_CHECK, event.getOldProfile().getId())
            && isAddressChangeRelevant(event)) {
            try {
                UUID taskId = UUID.randomUUID();
                Optional<ExcessMoneyCheckCommand> excessMoneyCheckCommand = getExcessMoneyCheckCommandFromProfileUpdatedEvent(event);
                if (excessMoneyCheckCommand.isEmpty()) {
                    return false;
                }
                log.info("[ProfileUpdatedEventConsumer] Handling profile update event with profile {} task {}",
                    event.getOldProfile().getId(), taskId);
                taskRequest.setData(getExcessMoneyCheckCommandByteArray(excessMoneyCheckCommand.get()))
                    .setTaskId(taskId)
                    .setType(TaskType.EXCESS_MONEY_CHECK.name());
                return true;
            } catch (RuntimeException ex) {
                log.error("[ProfileUpdatedEventConsumer] returned false due to error", ex);
                return false;
            }
        } else {
            log.info("[ProfileUpdatedEventConsumer] returned false");
            return false;
        }
    }

    public boolean isAddressChangeRelevant(ProfileUpdatedEvent event) {
        List<String> updatedPropertyNames = event.getUpdatedPropertyNames();
        Optional<Country> oldAddressCountry = Country.findByIso3Code(event.getOldProfile().getAddress().getCountryIso3Code());
        Optional<Country> newAddressCountry = Country.findByIso3Code(event.getNewProfile().getAddress().getCountryIso3Code());

        log.info("[ProfileUpdatedEventConsumer] oldAddressCountry {}, newAddressCountry {}, updatedPropertyNames {}",
            oldAddressCountry, newAddressCountry, updatedPropertyNames);
        return CollectionUtils.isNotEmpty(updatedPropertyNames) &&
            updatedPropertyNames.contains(ADDRESS_COUNTRY_PROPERTY_NAME) &&
            oldAddressCountry.isPresent() && newAddressCountry.isPresent() &&
            !Objects.equals(oldAddressCountry.get(), newAddressCountry.get()) &&
            INTERESTED_ADDRESS_COUNTRY_LIST.contains(newAddressCountry.get());
    }

    private byte[] getExcessMoneyCheckCommandByteArray(ExcessMoneyCheckCommand excessMoneyCheckCommand) {
        return jsonConverter.fromObject(excessMoneyCheckCommand).getBytes(StandardCharsets.UTF_8);
    }

    private Optional<ExcessMoneyCheckCommand> getExcessMoneyCheckCommandFromProfileUpdatedEvent(ProfileUpdatedEvent event) {
        Long profileId = event.getOldProfile().getId();
        Instant eventTime = event.getNewProfile().getUpdatedAt().toInstant(ZoneOffset.UTC);
        Optional<Country> newAddressCountry = Country.findByIso3Code(event.getNewProfile().getAddress().getCountryIso3Code());
        if (newAddressCountry.isEmpty()) {
            return Optional.empty();
        }
        SiteCurrency eventCurrency = SiteCurrency.findByAlpha3Code(newAddressCountry.get().currencyCode());
        log.info("[ProfileUpdatedEventConsumer] creating excessMoneyCommand with the following: profileId {}, eventTime {}, eventCurrency {}",
            profileId, eventTime, eventCurrency);
        return Optional.of(new ExcessMoneyCheckCommand(profileId, eventCurrency, eventTime));
    }
}
