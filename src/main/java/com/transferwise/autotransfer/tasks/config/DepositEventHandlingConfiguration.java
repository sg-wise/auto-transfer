package com.transferwise.autotransfer.tasks.config;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.infrastructure.service.ExcessMoneyConditionService;
import com.transferwise.autotransfer.model.ExcessMoneyCheckCommand;
import com.transferwise.autotransfer.receiveonly.tasks.AutoTransferCreatedEventReplayProcessor;
import com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositTaskProcessor;
import com.transferwise.autotransfer.tasks.KafkaTopics;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.tasks.consumers.DepositEventConsumer;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskHandler;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.kafka.processor.api.MessageBucket;
import com.wise.kafka.processor.api.dsl.WkpDsl;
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
    public MessageBucket<String, byte[]> depositEventToExcessMoneyWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "depositExcessMoney",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            this::excessMoneyEventIdProviderWkp,
            evt -> profileHasExcessMoney(evt.getProfileId(), evt.getTarget().getAmount().getCurrency()),
            this::depositEventToExcessMoneyTaskParamProvider
        );
    }

    @Bean
    public IKafkaMessageHandler<String> depositEventToReceiveOnlyDepositTask() {
        return taskConfigurationHelper.buildKafkaToTwTaskHandler(
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            evt -> isReceiveOnlyProfile(evt.getProfileId()),
            TaskType.RECEIVE_ONLY_DEPOSIT.name(),
            this::eventIdProvider);
    }

    @Bean
    public MessageBucket<String, byte[]> depositEventToReceiveOnlyDepositWkpTask(WkpDsl wkpDsl) {
        return taskConfigurationHelper.buildWkpToTwTaskHandler(
            wkpDsl,
            "receiveOnlyBalanceDeposit",
            KafkaTopics.BALANCE_DEPOSIT_EVENT_TOPIC,
            DepositEvent.class,
            this::eventIdProvider,
            evt -> isReceiveOnlyProfile(evt.getProfileId()),
            this::depositEventToReceiveOnlyTaskParamProvider
        );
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
            return !excessMoneyConditionService.getExcessMoney(profileId, depositCurrency).isEmpty();
        } catch (Exception ex) {
            log.error("Unable to check excess-money for profile {}: {}", profileId, ex.getMessage(), ex);
            return false;
        }
    }

    private UUID eventIdProvider(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("receive-only-deposit-" + event.getStepId()).getBytes());
    }

    private UUID eventIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("receive-only-deposit-wkp-" + event.getStepId()).getBytes());
    }

    private UUID excessMoneyEventIdProviderWkp(DepositEvent event) {
        return UUID.nameUUIDFromBytes(("excess-money-deposit-" + event.getStepId()).getBytes());
    }

    private ExcessMoneyCheckCommand getExcessMoneyCheckCommandFromDepositEvent(DepositEvent event) {
        SiteCurrency excessMoneyCheckCommandCurrency = event.getTarget().getAmount().getCurrency();
        return new ExcessMoneyCheckCommand(event.getProfileId(), excessMoneyCheckCommandCurrency, event.getCreationTime());
    }

    private WkpTwTaskParams<Object> depositEventToExcessMoneyTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.EXCESS_MONEY_CHECK.name())
            .uniqueId(excessMoneyEventIdProviderWkp(event))
            .taskPayload(getExcessMoneyCheckCommandFromDepositEvent(event))
            .build();
    }

    private WkpTwTaskParams<Object> depositEventToReceiveOnlyTaskParamProvider(DepositEvent event) {
        return WkpTwTaskParams.builder()
            .taskType(TaskType.RECEIVE_ONLY_DEPOSIT.name())
            .uniqueId(eventIdProviderWkp(event))
            .taskPayload(event)
            .build();
    }
}
