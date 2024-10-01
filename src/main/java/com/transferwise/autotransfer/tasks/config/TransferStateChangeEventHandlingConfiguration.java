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
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class TransferStateChangeEventHandlingConfiguration {

	private final TaskConfigurationHelper taskConfigurationHelper;
	private final BalanceDepositWithdrawalRepository balanceDepositWithdrawalRepository;
    private final List<ITransferStateChangeEventProcessor> transferStateChangeEventProcessors;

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
    public MessageBucket<String, byte[]> receiveOnlyTransferBounceBackWkpToCancellationTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "receiveOnlyTransferStateChange",
            KafkaTopics.TRANSFER_STATE_CHANGE,
            TransferStateChangeEvent.class,
            this::receiveOnlyDepositBounceBackUniqueIdProvider,
            isBounceBackStateEvent.and(didAutoTransferInitiateWithdrawalForTransfer),
            this::receiveOnlyDepositBounceTaskParamsProvider
        );
    }

    @Bean
    public MessageBucket<String, byte[]> transferStateChangeForHandlingEstimatesWkp(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "jpnType1TransferStateChange",
            KafkaTopics.TRANSFER_STATE_CHANGE,
            TransferStateChangeEvent.class,
            this::transferStateChangeEstimatesUniqueIdProvider,
            this::handlesTransferStateChangeForEstimates,
            this::transferStateChangeEstimatesTaskParamsProvider
        );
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

    private UUID receiveOnlyDepositBounceBackUniqueIdProvider(TransferStateChangeEvent event) {
        return UUID.nameUUIDFromBytes(("receive-only-deposit-wkp-bounceback-" + event.getEventUuid()).getBytes());
    }

    private UUID transferStateChangeEstimatesUniqueIdProvider(TransferStateChangeEvent event) {
        return UUID.nameUUIDFromBytes(("wkp-" + event.getNewState() + "-" + event.getTransferId()).getBytes());
    }

    private boolean handlesTransferStateChangeForEstimates(TransferStateChangeEvent event) {
        return fetchTaskToBeCreated(event).isPresent();
    }

    private WkpTwTaskParams<Object> receiveOnlyDepositBounceTaskParamsProvider(TransferStateChangeEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.RECEIVE_ONLY_DEPOSIT_BOUNCE_BACK_CANCELLATION.name())
            .uniqueId(receiveOnlyDepositBounceBackUniqueIdProvider(event))
            .taskPayload(event)
            .build();
    }

    private Optional<TaskParams> fetchTaskToBeCreated(TransferStateChangeEvent event) {
        return transferStateChangeEventProcessors.stream()
            .filter(processor -> processor.handlesTransferStateChangeEvent(event))
            .map(processor -> processor.getTaskParams(event))
            .findFirst();
    }

    private WkpTwTaskParams<Object> transferStateChangeEstimatesTaskParamsProvider(TransferStateChangeEvent event) {
        var handler = fetchTaskToBeCreated(event);
        if (handler.isEmpty()) {
            // If there is no handler for event, it should get filtered out
            log.info("Handler is empty for the transfer state change event {}", event.getNewState());
            return null;
        }
        return WkpTwTaskParams.builder()
            .taskType(handler.get().getTaskType().name())
            .uniqueId(transferStateChangeEstimatesUniqueIdProvider(event))
            .taskPayload(event)
            .delayInMs(handler.get().getDelayInMillis())
            .build();
    }
}
