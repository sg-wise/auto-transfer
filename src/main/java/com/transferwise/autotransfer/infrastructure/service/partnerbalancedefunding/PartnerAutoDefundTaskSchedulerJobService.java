package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;

import com.transferwise.autotransfer.cron.TriggerBalanceAutoDefundFlowCronJob;
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.BaseTask;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.impl.jobs.JobsService;
import com.transferwise.tasks.impl.jobs.interfaces.IJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PartnerAutoDefundTaskSchedulerJobService extends JobsService {

    @Autowired
    private final ITaskDataSerializer taskDataSerializer;

    @Autowired
    private final ITasksService tasksService;

    private final PartnersService partnersService;
    private final PartnerAutoDefundMetrics partnerAutoDefundMetrics;

    /**
     * This overridden method additionally ensures that the specific task being looked for has been registered. See
     * {@link com.transferwise.tasks.impl.jobs.JobTaskHandler}.handles() for more context.
     */
    @Override
    public IJob getJobFor(IBaseTask task) {

        ensureAutoDefundTaskSchedulerRegistered(task);
        IJob autoDefundTaskScheduler = super.getJobFor(task);

        if (autoDefundTaskScheduler != null) {
            log.info("{} found. taskId={}", autoDefundTaskScheduler.getUniqueName(), task.getId());
        } else {
            log.error("No active Job found. taskId={},", task.getId());
        }

        return autoDefundTaskScheduler;
    }

    /**
     * Will only register if new.
     */
    public void ensureAllAutoTransferTaskSchedulersRegistered() {
        try {
            for (AutoDefundPartnerConfig autoDefundPartner : partnersService.getAutoDefundPartners()) {
                for (Long balanceId : autoDefundPartner.balanceIdToDefundCron().keySet()) {
                    ensureAutoDefundTaskSchedulerRegistered(createScheduledTask(autoDefundPartner.partnerId(), balanceId));
                }
            }
        } catch (Exception e) {
            log.error("Error registering partner auto-defund task schedulers", e);
        }
    }

    private void ensureAutoDefundTaskSchedulerRegistered(IBaseTask task) {
        if (!isAutoDefundTask(task)) {
            return;
        }

        IJob activeJob = super.getJobFor(task);
        if (activeJob == null) {
            String taskData = StringUtils.substringAfter(task.getType(), "#");

            if (!isValidTaskDataFormat(taskData)) {
                log.warn("Invalid task data format, cannot extract partnerId and balanceId. taskType={}", task.getType());
                return;
            }

            String partnerId = extractPartnerId(taskData);
            Long balanceId = extractBalanceId(taskData);

            register(new TriggerBalanceAutoDefundFlowCronJob(partnersService, taskDataSerializer, tasksService, partnerId, balanceId));
            log.info("No active job detected. Initializing auto-defund task scheduler for partner {} with balance {}", partnerId, balanceId);
            initJobs(false);
            partnerAutoDefundMetrics.incrementAutoDefundCronJobCreated(partnerId, balanceId);
        } else {
            log.info("Auto-defund task scheduler already registered. taskId={}", activeJob.getTaskId());
        }
    }

    private boolean isAutoDefundTask(IBaseTask task) {
        if (task.getType() == null) {
            return false;
        }
        String uniqueName = StringUtils.substringAfter(task.getType(), "|");
        return uniqueName.startsWith(TriggerBalanceAutoDefundFlowCronJob.class.getSimpleName() + "#");
    }

    private boolean isValidTaskDataFormat(String taskData) {
        if (StringUtils.isBlank(taskData) || !taskData.contains("_")) {
            return false;
        }
        String partnerId = StringUtils.substringBefore(taskData, "_");
        if (StringUtils.isBlank(partnerId)) {
            return false;
        }
        String balanceIdStr = StringUtils.substringAfter(taskData, "_");
        try {
            Long.parseLong(balanceIdStr);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private BaseTask createScheduledTask(String partnerId, Long balanceId) {
        return new BaseTask().setType("TaskJob|" + TriggerBalanceAutoDefundFlowCronJob.getUniqueNameFor(partnerId, balanceId));
    }

    private String extractPartnerId(String taskData) {
        return StringUtils.substringBefore(taskData, "_");
    }

    private Long extractBalanceId(String taskData) {
        return Long.valueOf(StringUtils.substringAfter(taskData, "_"));
    }
}
