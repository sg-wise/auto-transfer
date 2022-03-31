package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.profile.RestProfileClient;
import com.transferwise.autotransfer.client.transfer.RestTransferClient;
import com.transferwise.autotransfer.infrastructure.pipeline.DepositIssueTransferPipeline;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.baseutils.UuidUtils;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.NoRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static com.transferwise.common.baseutils.UuidUtils.generatePrefixCombUuid;
import static com.transferwise.fx.payment.SiteCurrency.*;
import static java.util.Objects.requireNonNull;
import static lombok.AccessLevel.PRIVATE;

/**
 * DDEXP-1957 - ApplePay incident handling tooling. Remove after use.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@FieldDefaults(level = PRIVATE, makeFinal = true)
public class IncidentRefundTaskProcessor implements ISyncTaskProcessor, ITaskHandler {

    static Map<SiteCurrency, Long> BANK_ACCOUNTS = Map.of(
            USD, 294L,  // Balance US
            CHF, 296L,  // Balance CH
            SGD, 317L,  // Balance SG
            AUD, 300L); // Balance AU

    static Map<SiteCurrency, BigDecimal> AMOUNT_LIMITS = Map.of(
            USD, BigDecimal.valueOf(2_000),
            CHF, BigDecimal.valueOf(50),
            SGD, BigDecimal.valueOf(10),
            AUD, BigDecimal.valueOf(10));

    static String TAG = "overcharge-incidents";
    static String REFERENCE = "fee refund";

    JsonConverter jsonConverter;
    RestProfileClient profileClient;
    RestTransferClient transferClient;

    ITasksService tasksService;
    ITaskDataSerializer taskDataSerializer;
    DepositIssueTransferPipeline depositIssueTransferPipeline;
    PayinServiceClient payinServiceClient;
    AddTagTaskProcessor addTagTaskProcessor;

    ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(4);
    ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy().setMaxProcessingDuration(Duration.ofMinutes(1));

    public void trigger(Long profileId, BigDecimal amount, SiteCurrency currency){
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Amount must be positive!");
        }
        var data = new EventData(profileId, amount, currency, generatePrefixCombUuid());
        tasksService.addTask(new ITasksService
                .AddTaskRequest()
                .setTaskId(generatePrefixCombUuid())
                .setData(taskDataSerializer.serializeToJson(data))
                .setSubType(profileId.toString()) // so we know which entry fails on task error
                .setType(TaskType.INCIDENT_REFUND.name()));
    }

    @Override
    public ITaskProcessor getProcessor(IBaseTask task) {
        return this;
    }

    @Override
    public ITaskRetryPolicy getRetryPolicy(IBaseTask task) {
        return new NoRetryPolicy();
    }

    @Override
    public ITaskConcurrencyPolicy getConcurrencyPolicy(IBaseTask task) {
        return concurrencyPolicy;
    }

    @Override
    public ITaskProcessingPolicy getProcessingPolicy(IBaseTask task) {
        return processingPolicy;
    }

    @Override
    public boolean handles(IBaseTask task) {
        return TaskType.INCIDENT_REFUND.name().equals(task.getType());
    }

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class EventData {
        Long profileId;
        BigDecimal amount;
        SiteCurrency currency;
        UUID uuid;
    }

    @SneakyThrows
    @Override
    public ProcessResult process(ITask task) {
        var data = jsonConverter.toObject(task.getData(), EventData.class);

        var profileId = data.getProfileId();
        var currency = data.getCurrency();
        var amount = data.getAmount();
        var eventId = data.getUuid();

        log.info("[DDEXP-1957] Refund transfer will be created for profile {} {} {}", profileId, currency, amount);

        if (AMOUNT_LIMITS.get(currency).compareTo(amount) < 0) {
            // just as a safety measure, we do not allow sending too much money at once.
            throw new IllegalStateException("Cannot send money over limit for profile " + profileId);
        }

        var profile = profileClient.getProfileById(profileId);

        Long recipient = depositIssueTransferPipeline.getOrCreateEmptyRecipient(profile, currency).getId();
        PublicTransferDto createdTransfer = depositIssueTransferPipeline.createTransferWithQuote(profile, currency, amount, recipient, eventId, false, cmd -> {
            cmd.setPaymentReference(REFERENCE);
        });

        log.info("[DDEXP-1957] Refund recipient {} transfer {} for profile {}", recipient, createdTransfer.getId(), profileId);

        Long transferId = createdTransfer.getId();
        Long bankAccountId = requireNonNull(BANK_ACCOUNTS.get(currency));

        addTagTaskProcessor.trigger(transferId, TAG);

        transferClient.cancelTransfer(transferId);
        payinServiceClient.markReceived(transferId, bankAccountId);

        return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    }
}
