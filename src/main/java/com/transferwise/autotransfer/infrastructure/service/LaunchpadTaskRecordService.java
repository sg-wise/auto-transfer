package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.persistence.model.LaunchpadTask;
import com.transferwise.autotransfer.persistence.repository.LaunchpadTaskRepository;
import java.time.Instant;
import java.util.List;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
public class LaunchpadTaskRecordService {

    private final LaunchpadTaskRepository repository;

    public LaunchpadTask createLaunchpadTaskEntry(Long profileId, Long balanceReservationId) {
        LaunchpadTask task = LaunchpadTask.builder().profileId(profileId).balanceReservationId(balanceReservationId).build();
        repository.save(task);
        return task;
    }

    public LaunchpadTask markLaunchpadTaskEntryAsClosed(Long launchpadTaskId) {
        LaunchpadTask task = repository.findLaunchpadTaskById(launchpadTaskId);
        task.setClosedAt(Instant.now());
        repository.save(task);
        return task;
    }

    public List<LaunchpadTask> getAllOpenLaunchpadTaskForProfileId(Long profileId) {
        return repository.findOpenLaunchpadTaskByProfileId(profileId);
    }
}
