package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.receiveonly.tasks.AutoTransferCreatedEventReplayProcessor;
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositTaskProcessor;
import com.transferwise.autotransfer.tasks.consumers.BankDetailsPaymentStateChangeEventConsumer;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.consumers.DepositEventConsumer;
import com.transferwise.autotransfer.tasks.consumers.KafkaToTaskConsumer;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.UUID;

import static com.transferwise.autotransfer.tasks.TaskType.REPLAY_AUTO_TRANSFER_CREATED_EVENT;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class DepositEventHandlingConfiguration {

	private final TaskConfigurationHelper taskConfigurationHelper;
    private final ExcessMoneyConditionService excessMoneyConditionService;

	public final ITaskRetryPolicy receiveOnlyDepositProcessingRetryPolicy =
			new ExponentialTaskRetryPolicy().setDelay(Duration.ofSeconds(15))
			                                .setMaxDelay(Duration.ofMinutes(10))
			                                .setMaxCount(432); // ~72hrs

	@Qualifier("cached")
	private final BalanceClient balanceClient;

    @Bean
    public KafkaMessageToTaskConverter<?> depositEventToExcessMoneyTask() {
        return new DepositEventConsumer(excessMoneyConditionService).getMessageToTaskConverter();
    }

    @Bean
    public IKafkaMessageHandler<String> depositEventToExcessMoneyTaskMessageHandler() {
        return taskConfigurationHelper.buildKafkaToTwTaskHandler(
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            evt -> {
                boolean willHandle = profileHasExcessMoney(evt.getProfileId(), evt.getTarget().getAmount().getCurrency());
                if(willHandle) {
                    log.info("[depositEventToExcessMoneyTaskMessageHandler] handling deposit event with step id {} for profile {}",
                        evt.getStepId(), evt.getProfileId());
                }
                return willHandle;
            },
            TaskType.EXCESS_MONEY_CHECK.name(),
            evt -> UUID.randomUUID());
    }

	@Bean
	public IKafkaMessageHandler<String> depositEventToReceiveOnlyDepositTask() {
		return taskConfigurationHelper.buildKafkaToTwTaskHandler(
				KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
				DepositEvent.class,
				evt -> isReceiveOnlyProfile(evt.getProfileId()),
				TaskType.RECEIVE_ONLY_DEPOSIT.name(),
				evt -> UUID.nameUUIDFromBytes(("receive-only-deposit-" + evt.getStepId()).getBytes()));
	}

	@Bean
	public ITaskHandler depositEventTaskHandler(ReceiveOnlyDepositTaskProcessor receiveOnlyDepositTaskProcessor) {
		return taskConfigurationHelper.buildTaskHandler(
				task -> TaskType.RECEIVE_ONLY_DEPOSIT.name().equals(task.getType()),
				receiveOnlyDepositTaskProcessor,
				receiveOnlyDepositProcessingRetryPolicy
			);
	}

	@Bean
	public ITaskHandler autoTransferEventReplayHandler(AutoTransferCreatedEventReplayProcessor autoTransferCreatedEventReplayProcessor) {
		return taskConfigurationHelper.buildTaskHandler(REPLAY_AUTO_TRANSFER_CREATED_EVENT.name(), autoTransferCreatedEventReplayProcessor);
	}


	private boolean isReceiveOnlyProfile(Long profileId) {
		try {
			return balanceClient.isProfileReceiveOnlyEligible(profileId);
		} catch (Exception ex) {
			log.error("Unable to check if profile is RECEIVE_ONLY. profile-id:{} error:{}", profileId, ex.getMessage(), ex);
			// for r.INR we will have extra checks down the line. So in case of error - safe to just create the task.
			return true;
		}
	}

    private boolean profileHasExcessMoney(Long profileId, SiteCurrency depositCurrency) {
        try {
            return !excessMoneyConditionService.getExcessMoneyList(profileId, depositCurrency).isEmpty();
        } catch (Exception ex) {
            log.error("Unable to check excess-money for profile {}: {}", profileId, ex.getMessage(), ex);
            return false;
        }
    }
}
