package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.transferwise.autotransfer.persistence.repository.HoldLimitBreachRepository;
import com.wise.service.task.interfaces.Money;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class HoldLimitBreachRecordService {

    private final HoldLimitBreachRepository repository;

    public HoldLimitBreach createHoldLimitBreachEntry(Long profileId, Long balanceReservationId, Money holdLimitBreachTaskAmount) {
        HoldLimitBreach task = HoldLimitBreach.builder()
            .profileId(profileId)
            .balanceReservationId(balanceReservationId)
            .currency(holdLimitBreachTaskAmount != null ? holdLimitBreachTaskAmount.getCurrency().name() : null)
            .amount(holdLimitBreachTaskAmount != null ? holdLimitBreachTaskAmount.getAmount() : null)
            .build();
        repository.save(task);
        return task;
    }

    public HoldLimitBreach markHoldLimitBreachAsClosed(Long holdLimitBreachId, HoldLimitBreachClosingReason closingReason) {
        HoldLimitBreach task = repository.findHoldLimitBreachById(holdLimitBreachId);
        task.setClosedAt(Instant.now());
        task.setClosingReason(closingReason);
        repository.save(task);
        return task;
    }

    public HoldLimitBreach getHoldLimitBreachById(Long holdLimitBreachId) {
        return repository.findHoldLimitBreachById(holdLimitBreachId);
    }

    public Optional<HoldLimitBreach> getHoldLimitBreachByBalanceReservationId(Long balanceReservationId) {
        List<HoldLimitBreach> tasks = repository.findHoldLimitBreachByBalanceReservationId(balanceReservationId);
        if (tasks.isEmpty()) {
            return Optional.empty();
        } else if (tasks.size() == 1) {
            return Optional.of(tasks.getFirst());
        } else {
            tasks.sort((t1, t2) -> t1.getCreatedAt().compareTo(t2.getCreatedAt()));
            log.error("Multiple HoldLimitBreaches found for balanceReservationId: {}", balanceReservationId);
            return Optional.of(tasks.getFirst());
        }
    }

    public List<HoldLimitBreach> getAllOpenHoldLimitBreachForProfileId(Long profileId) {
        return repository.findOpenHoldLimitBreachByProfileId(profileId);
    }
}
