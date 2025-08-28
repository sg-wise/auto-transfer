package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

public interface LaunchpadTaskRepository extends CrudRepository<LaunchpadTask, Long> {

    LaunchpadTask findLaunchpadTaskById(Long id);

    Optional<LaunchpadTask> findLaunchpadTaskByBalanceReservationId(Long balanceReservationId);

    @Query(
        "SELECT * " +
            "FROM launchpad_task task " +
            "WHERE task.profile_id = :profileId " +
            "AND task.closed_at IS NULL " +
            "ORDER BY task.created_at ASC"
    )
    List<LaunchpadTask> findOpenLaunchpadTaskByProfileId(@Param("profileId") Long profileId);

}
