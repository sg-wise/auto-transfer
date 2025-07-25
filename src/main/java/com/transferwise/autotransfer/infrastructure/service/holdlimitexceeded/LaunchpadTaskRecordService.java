package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
import com.transferwise.autotransfer.persistence.repository.LaunchpadTaskRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

    public LaunchpadTask markLaunchpadTaskEntryAsClosed(Long launchpadTaskId, LaunchpadTaskClosingReason closingReason) {
        LaunchpadTask task = repository.findLaunchpadTaskById(launchpadTaskId);
        task.setClosedAt(Instant.now());
        task.setClosingReason(closingReason);
        repository.save(task);
        return task;
    }

    public LaunchpadTask getLaunchpadTaskById(Long launchpadTaskId) {
        return repository.findLaunchpadTaskById(launchpadTaskId);
    }

    public Optional<LaunchpadTask> getLaunchpadTaskByBalanceReservationId(Long balanceReservationId) {
        return repository.findLaunchpadTaskByBalanceReservationId(balanceReservationId);
    }

    public List<LaunchpadTask> getAllOpenLaunchpadTaskForProfileId(Long profileId) {
        return repository.findOpenLaunchpadTaskByProfileId(profileId);
    }
}
