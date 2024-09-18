package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.consumers.ProfileUpdatedEventConsumer;
import com.transferwise.autotransfer.tasks.processor.ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.profile.interfaces.ProfileEvent;
import com.transferwise.profile.interfaces.ProfileUpdatedEvent;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
@Configuration
public class ProfileUpdatedEventHandlingConfiguration {

	private final ISystemOptionService systemOptionService;
	private final TaskConfigurationHelper taskConfigurationHelper;
	private final ReceiveOnlyProfileAddressCountryUpdatedTaskProcessor receiveOnlyProfileAddressCountryUpdatedTaskProcessor;

	@Qualifier("cached")
	private final BalanceClient balanceClient;
    private final FeatureServiceClient featureServiceClient;

	private static final String ADDRESS_COUNTRY_PROPERTY_NAME = "address.country";

    @Bean
    public KafkaMessageToTaskConverter<?> profileUpdatedEventExcessMoneyTask() {
        return new ProfileUpdatedEventConsumer(featureServiceClient).getMessageToTaskConverter();
    }

    @Bean
	public IKafkaMessageHandler<String> profileUpdatedEventToTask() {
		return taskConfigurationHelper.buildKafkaToTwTaskHandler(
				KafkaTopics.PROFILE_UPDATED,
				ProfileEvent.class,
				this::isInterestedInEvent,
				TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name(),
				null
		);
	}

	@Bean
	public ITaskHandler receiveOnlyProfileAddressCountryUpdatedTaskHandler() {
		return taskConfigurationHelper.buildTaskHandler(
				task -> TaskType.RECEIVE_ONLY_PROFILE_ADDRESS_COUNTRY_UPDATED.name().equals(task.getType()), receiveOnlyProfileAddressCountryUpdatedTaskProcessor
		);
	}

	private boolean isInterestedInEvent(ProfileEvent event) {
		if (!systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_COMPLIANCE_CHECK, false)) {
			return false;
		}

		return Optional.ofNullable(event)
				.filter(evt -> ProfileUpdatedEvent.class.isAssignableFrom(evt.getClass()))
				.map(ProfileUpdatedEvent.class::cast)
				.filter(profileUpdatedEvent -> {
					List<String> updatedPropertyNames = profileUpdatedEvent.getUpdatedPropertyNames();

					// check if address was updated & profile has receive only eligibility
					return CollectionUtils.isNotEmpty(updatedPropertyNames) && updatedPropertyNames.contains(ADDRESS_COUNTRY_PROPERTY_NAME) && isReceiveOnlyProfile(profileUpdatedEvent.getAggregateId());
				})
				.isPresent();
	}

	private boolean isReceiveOnlyProfile(Long profileId) {
		try {
			return balanceClient.isProfileReceiveOnlyEligible(profileId);
		} catch (Exception ex) {
			log.error("Unable to check if profile is RECEIVE_ONLY for profileId={}", profileId, ex);
			// will return true to be on the safer side since this is compliance related, the only side effect is slack messages being sent wrongly
			return true;
		}
	}

}
