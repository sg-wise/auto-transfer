package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.persistence.repository.BalanceDepositWithdrawalRepository;
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositBounceBackCancellationProcessor;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.transfer.api.RequestStateName;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class TransferStateChangeEventHandlingConfiguration {

	private final TaskConfigurationHelper taskConfigurationHelper;
	private final BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository;

	private final Predicate<TransferStateChangeEvent> isBounceBackStateEvent = event ->
			Optional.ofNullable(event.getNewState())
			        .filter(RequestStateName.BOUNCED_BACK.name()::equals)
			        .isPresent();

	private final Predicate<TransferStateChangeEvent> didAutoTransferInitiateWithdrawalForTransfer =
			event -> didAutoTransferInitiateWithdrawalForTransfer(event.getTransferId());

	@Bean
	public IKafkaMessageHandler<String> receiveOnlyTransferBounceBackToCancellationTask() {
		return taskConfigurationHelper.buildKafkaToTwTaskHandler(
				KafkaTopics.TRANSFER_STATE_CHANGE,
				TransferStateChangeEvent.class,
				isBounceBackStateEvent.and(didAutoTransferInitiateWithdrawalForTransfer),
				TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_CANCELLATION.name(),
				evt -> UUID.nameUUIDFromBytes(("receive-only-deposit-bounceback-" + evt.getEventUuid()).getBytes()));
	}

	@Bean
	public ITaskHandler receiveOnlyTransferBounceBackToCancellationTaskHandler(ReceiveOnlyDepositBounceBackCancellationProcessor receiveOnlyDepositBounceBackCancellationProcessor) {
		return taskConfigurationHelper.buildTaskHandler(
				TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_CANCELLATION.name(),
				receiveOnlyDepositBounceBackCancellationProcessor);
	}

	private boolean didAutoTransferInitiateWithdrawalForTransfer(Long transferId) {
		return balanceDepositWithdrawalRepository.existsByDepositTransferId(transferId);
	}
}
