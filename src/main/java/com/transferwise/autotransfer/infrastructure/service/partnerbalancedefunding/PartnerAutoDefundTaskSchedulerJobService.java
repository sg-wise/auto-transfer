package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;

import static com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerLoggingUtils.kv;
import static com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerLoggingUtils.partnerIdKv;
import static com.transferwise.autotransfer.tasks.TaskType.PARTNER_BALANCE_AUTO_DEFUND_CRON_SCHEDULER;

import com.transferwise.autotransfer.cron.TriggerBalanceAutoDefundFlowCronJob;
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.BaseTask;
import com.transferwise.tasks.domain.IBaseTask;
import com.transferwise.tasks.impl.jobs.JobsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PartnerAutoDefundTaskSchedulerJobService {

    @Autowired
    private final ITaskDataSerializer taskDataSerializer;

    @Autowired
    private final ITasksService tasksService;

    private final PartnersService partnersService;
    private final JobsService jobsService;
    private final PartnerAutoDefundMetrics partnerAutoDefundMetrics;

    public void ensureAllAutoTransferTaskSchedulersRegistered() {
        try {
            for (AutoDefundPartnerConfig autoDefundPartner : partnersService.getAutoDefundPartners()) {
                log.info("Processing auto-defund partner. {}", autoDefundPartner.toString());
                for (Long balanceId : autoDefundPartner.balanceIdToDefundCron().keySet()) {
                    log.info("Registering auto-defund task scheduler for partner. {}", kv("partnerId", autoDefundPartner.partnerId()));
                    ensureAutoDefundTaskSchedulerRegistered(createScheduledTask(autoDefundPartner.partnerId(), balanceId));
                }
            }
            log.info("Successfully registered all partner auto-defund task schedulers");

        } catch (Exception e) {
            log.error("Error registering partner auto-defund task schedulers", e);
        }
    }

    private void ensureAutoDefundTaskSchedulerRegistered(IBaseTask task) {
        String taskData = StringUtils.substringAfter(task.getType(), "|");
        String partnerId = extractPartnerId(taskData);
        Long balanceId = extractBalanceId(taskData);
        if (!isRegistered(partnerId, balanceId)) {
            try {
                jobsService.register(new TriggerBalanceAutoDefundFlowCronJob(
                    partnersService,
                    taskDataSerializer,
                    tasksService,
                    partnerId,
                    balanceId
                ));
                partnerAutoDefundMetrics.incrementAutoDefundCronJobCreated(partnerId, balanceId);
            }
            catch (Exception e) {
                partnerAutoDefundMetrics.incrementAutoDefundCronJobFailure(partnerId, balanceId);
                log.error("Error registering auto-defund task scheduler for partner. {}", partnerIdKv(partnerId), e);
            }
        }
    }

    private BaseTask createScheduledTask(String partnerId, Long balanceId) {
        return new BaseTask().setType(PARTNER_BALANCE_AUTO_DEFUND_CRON_SCHEDULER.name() + "|" + partnerId + "_" + balanceId);
    }

    private boolean isRegistered(String partnerId, Long balanceId) {
        BaseTask veritableTask = new BaseTask().setType(PARTNER_BALANCE_AUTO_DEFUND_CRON_SCHEDULER.name() + "|" + partnerId + "_" + balanceId);
        return jobsService.getJobFor(veritableTask) != null;
    }

    private String extractPartnerId(String taskData) {
        return StringUtils.substringBefore(taskData, "_");
    }

    private Long extractBalanceId(String taskData) {
        return Long.valueOf(StringUtils.substringAfter(taskData, "_"));
    }
}
