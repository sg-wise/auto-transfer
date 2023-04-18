package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.persistence.model.MCADeactivationLog;
import com.transferwise.autotransfer.persistence.repository.MCADeactivationLogRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

import static com.transferwise.autotransfer.persistence.model.MCADeactivationLog.activationStatus.DEACTIVATE;

@Service
public class MCADeactivationLogService {
    @Autowired
    private MCADeactivationLogRepository repository;

    public MCADeactivationLog log(Long profileId, MCADeactivationLog.activationStatus activationStatus) {
        MCADeactivationLog log = MCADeactivationLog.builder()
            .profileId(profileId)
            .activationStatus(activationStatus.name())
            .build();

        return repository.save(log);
    }

    public Optional<MCADeactivationLog> getLatestLog(Long profileId) {
        return repository.findFirstByProfileIdOrderByCreatedAtDesc(profileId);
    }

    public boolean latestLogIsDeactivate(Long profileId) {
        Optional<MCADeactivationLog> log = getLatestLog(profileId);
        return log.isPresent() && DEACTIVATE.name().equals(log.get().getActivationStatus());
    }
}
