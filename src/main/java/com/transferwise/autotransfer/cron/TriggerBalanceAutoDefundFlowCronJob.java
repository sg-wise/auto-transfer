package com.transferwise.autotransfer.cron;

import static com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerLoggingUtils.partnerIdKv;
import static com.transferwise.autotransfer.tasks.TaskType.PARTNER_BALANCE_AUTO_DEFUND_FLOW_EXECUTION;

import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.DefundingFlowData;
import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnersService;
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig;
import com.transferwise.common.baseutils.clock.ClockHolder;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.ExponentialTaskRetryPolicy;
import com.transferwise.tasks.handler.SimpleTaskConcurrencyPolicy;
import com.transferwise.tasks.handler.SimpleTaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskConcurrencyPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskProcessingPolicy;
import com.transferwise.tasks.handler.interfaces.ITaskRetryPolicy;
import com.transferwise.tasks.impl.jobs.interfaces.IJob;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.support.CronExpression;

@Slf4j
@RequiredArgsConstructor
public class TriggerBalanceAutoDefundFlowCronJob implements IJob {

    private final ITaskProcessingPolicy processingPolicy = new SimpleTaskProcessingPolicy();
    private final ITaskConcurrencyPolicy concurrencyPolicy = new SimpleTaskConcurrencyPolicy(1);
    private final ITaskRetryPolicy failureRetryPolicy = new ExponentialTaskRetryPolicy()
        .setDelay(Duration.ofMinutes(1))
        .setMultiplier(2)
        .setMaxCount(3)
        .setMaxDelay(Duration.ofMinutes(20));

    private final PartnersService partnersService;
    private final ITaskDataSerializer taskDataSerializer;
    private final ITasksService tasksService;
    private final String partnerId;
    private final Long balanceId;

    public static String getUniqueNameFor(@NonNull String partnerId, @NonNull Long balanceId) {
        return TriggerBalanceAutoDefundFlowCronJob.class.getSimpleName() + "#" + partnerId + "_" + balanceId;
    }

    @Override
    public ITaskProcessingPolicy getProcessingPolicy() {
        return processingPolicy;
    }

    @Override
    public ITaskConcurrencyPolicy getConcurrencyPolicy() {
        return concurrencyPolicy;
    }

    @Override
    public ITaskRetryPolicy getFailureRetryPolicy() {
        return failureRetryPolicy;
    }

    @Override
    public String getUniqueName() {
        return getUniqueNameFor(partnerId, balanceId);
    }

    @Override
    public ZonedDateTime getNextRunTime() {
        Optional<ZonedDateTime> nextExecutionTime = getNextExecutionTime(partnerId, ClockHolder.getClock().instant());
        if (nextExecutionTime.isEmpty()) {
            log.error("Failed to get next execution time for defunding task, skipping today. partner: {} balanceId: {}", partnerId, balanceId);
        }
        return nextExecutionTime
            .orElseGet(() -> ZonedDateTime.ofInstant(ClockHolder.getClock().instant().plus(1, ChronoUnit.DAYS), ZoneOffset.UTC));
    }

    @Override
    public ProcessResult process(@NonNull ITask task) {
        try {
            AutoDefundPartnerConfig partnerConfig = getDefundingPartner()
                .orElseThrow(() -> new IllegalStateException("Auto defund partner config not found"));

            tasksService.addTask(new ITasksService
                    .AddTaskRequest()
                    .setData(taskDataSerializer.serializeToJson(new DefundingFlowData(balanceId, partnerConfig)))
                    .setType(PARTNER_BALANCE_AUTO_DEFUND_FLOW_EXECUTION.name())
            );
            log.info("Submitting partner balance auto defunding ignition task. {}", partnerIdKv(partnerId));

        } catch (RuntimeException e) {
            log.error("Error submitting partner balance auto defunding ignition task. {}", partnerIdKv(partnerId), e);
        }
        return new ProcessResult().setResultCode(ProcessResult.ResultCode.SUCCESS);
    }

    private Optional<ZonedDateTime> getNextExecutionTime(@NonNull String partnerId, @NonNull Instant from) {
        AutoDefundPartnerConfig partnerConfig = getDefundingPartner().orElse(null);
        if (partnerConfig == null) {
            log.error("Auto defund partner config not found during scheduling. {}", partnerIdKv(partnerId));
            return Optional.empty();
        }

        if (!partnerConfig.balanceIdToDefundCron().containsKey(balanceId)) {
            log.error("No defunding cron expression found for balanceId {} for partner {}", balanceId, partnerIdKv(partnerId));
            return Optional.empty();
        }

        String cronExpression = partnerConfig.balanceIdToDefundCron().get(balanceId);
        ZonedDateTime nextRunTime = CronExpression.parse(cronExpression).next(ZonedDateTime.ofInstant(from, ZoneOffset.UTC));

        if (nextRunTime == null) {
            log.error("Failed to calculate next execution time for cron expression {} for partner {}",
                cronExpression, partnerIdKv(partnerId));
            return Optional.empty();
        }
        log.info("Next execution time for partner auto defund task: {}", nextRunTime);

        return Optional.of(nextRunTime);
    }

    private Optional<AutoDefundPartnerConfig> getDefundingPartner() {
        return partnersService.getAutoDefundPartners().stream()
            .filter(partner -> partner.partnerId().equals(partnerId))
            .findFirst();
    }
}
