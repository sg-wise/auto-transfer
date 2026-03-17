package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import java.util.List;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

public interface HoldLimitBreachRepository extends CrudRepository<HoldLimitBreach, Long> {

    HoldLimitBreach findHoldLimitBreachById(Long id);

    List<HoldLimitBreach> findHoldLimitBreachByBalanceReservationId(Long balanceReservationId);

    @Query(
        "SELECT * " +
            "FROM launchpad_task task " +
            "WHERE task.profile_id = :profileId " +
            "AND task.closed_at IS NULL " +
            "ORDER BY task.created_at ASC"
    )
    List<HoldLimitBreach> findOpenHoldLimitBreachByProfileId(@Param("profileId") Long profileId);

    @Query(
        "SELECT * " +
            "FROM launchpad_task task " +
            "WHERE task.profile_id = :profileId " +
            "AND (:filterByClosed = FALSE OR task.closed_at IS NOT NULL) " +
            "AND (:filterByOpen = FALSE OR task.closed_at IS NULL) " +
            "AND (:closingReason IS NULL OR task.closing_reason = :closingReason) " +
            "ORDER BY task.created_at ASC"
    )
    List<HoldLimitBreach> findHoldLimitBreachByProfileIdAndFilters(
        @Param("profileId") Long profileId,
        @Param("filterByClosed") boolean filterByClosed,
        @Param("filterByOpen") boolean filterByOpen,
        @Param("closingReason") HoldLimitBreachClosingReason closingReason
    );

}
