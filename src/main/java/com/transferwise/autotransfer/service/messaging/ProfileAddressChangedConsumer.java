package com.transferwise.autotransfer.service.messaging;

import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.common.domain.Country;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.common.utils.ExceptionUtils;
import com.transferwise.profile.events.AddressChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.annotation.EnableBinding;
import org.springframework.cloud.stream.annotation.StreamListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.Message;

import java.nio.charset.StandardCharsets;

@Slf4j
@RequiredArgsConstructor
@EnableBinding(ProfileServiceChannels.class)
public class ProfileAddressChangedConsumer {

	@Autowired
	JsonConverter jsonConverter;

	@StreamListener(ProfileServiceChannels.ADDRESS_CHANGE_EVENT)
	public void process(Message<byte[]> message) {

		try {
			ExceptionUtils.runUnchecked(() -> {
				String payload = new String(message.getPayload(), StandardCharsets.UTF_8);

				AddressChangedEvent event = jsonConverter.toObject(payload, AddressChangedEvent.class);
				if(Country.IN.countryISO2code().equals(event.getAddress().getCountryIso2Code())) {
					log.info("Received addressChangeEvent to IN address", event.getProfileId(), event.getAddress());
				}

			});
		} catch (Exception ex) {
			log.error("Exception while processing AddressChangeEvent", ex);
		} finally {
			Acknowledgment acknowledgment = message.getHeaders().get(KafkaHeaders.ACKNOWLEDGMENT, Acknowledgment.class);
			if (acknowledgment != null) {
				acknowledgment.acknowledge();
			} else {
				log.error("Failed to acknowledge message with Id {}, timestamp {}.", message.getHeaders().getId(), message.getHeaders().getTimestamp());
			}
		}
	}
}
