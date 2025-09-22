package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;

import static com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerLoggingUtils.kv;

import com.transferwise.t4b.partnersmanagement.client.core.domain.ConfigStoreSubscriber;
import com.transferwise.t4b.partnersmanagement.client.core.domain.Configuration;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PartnerAutoDefundTaskSchedulerRegistrar implements ConfigStoreSubscriber, InitializingBean {

    private final PartnerAutoDefundTaskSchedulerJobService partnerAutoDefundTaskSchedulerJobService;

    @Override
    public void afterPropertiesSet() {
        log.info("PartnerAutoDefundTaskSchedulerRegistrar initialized.");
    }

    @Override
    public void processNotification(@NonNull Configuration config) {
        log.info("processNotification. {}", kv("partnersManagementVersion", config.getVersion()));
        registerJobs();
    }

    @Override
    public void processNewConfiguration(@NonNull Configuration config) {
        log.info("processNewConfiguration: {}", kv("partnersManagementVersion", config.getVersion()));
        registerJobs();
    }

    private void registerJobs() {
        log.info("PartnerAutoDefundTaskSchedulerRegistrar attempting to register AutoDefund scheduled tasks.");
        partnerAutoDefundTaskSchedulerJobService.ensureAllAutoTransferTaskSchedulersRegistered();
    }
}
