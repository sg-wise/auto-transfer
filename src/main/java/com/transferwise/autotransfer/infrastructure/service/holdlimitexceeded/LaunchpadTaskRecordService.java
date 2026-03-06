package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
import com.transferwise.autotransfer.persistence.repository.LaunchpadTaskRepository;
import com.wise.service.task.interfaces.Money;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class LaunchpadTaskRecordService {

    private final LaunchpadTaskRepository repository;

    public LaunchpadTask createLaunchpadTaskEntry(Long profileId, Long balanceReservationId, @Nullable Money launchpadTaskAmount) {
        LaunchpadTask.LaunchpadTaskBuilder builder = LaunchpadTask.builder()
            .profileId(profileId)
            .balanceReservationId(balanceReservationId);

        if (launchpadTaskAmount != null) {
            builder.currency(launchpadTaskAmount.getCurrency().name())
                .amount(launchpadTaskAmount.getAmount());
        }

        LaunchpadTask task = builder.build();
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
        List<LaunchpadTask> tasks = repository.findLaunchpadTaskByBalanceReservationId(balanceReservationId);
        if (tasks.isEmpty()) {
            return Optional.empty();
        } else if (tasks.size() == 1) {
            return Optional.of(tasks.getFirst());
        } else {
            tasks.sort((t1, t2) -> t1.getCreatedAt().compareTo(t2.getCreatedAt()));
            log.error("Multiple LaunchpadTasks found for balanceReservationId: {}", balanceReservationId);
            return Optional.of(tasks.getFirst());
        }
    }

    public List<LaunchpadTask> getAllOpenLaunchpadTaskForProfileId(Long profileId) {
        return repository.findOpenLaunchpadTaskByProfileId(profileId);
    }
}
