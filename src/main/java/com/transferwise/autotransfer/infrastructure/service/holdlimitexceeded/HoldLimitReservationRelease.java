package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTask;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.LaunchpadTaskClosingReason;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
@Slf4j
@AllArgsConstructor
public class HoldLimitReservationRelease {

    private final LaunchpadTaskService launchpadTaskService;
    private final LaunchpadTaskRecordService launchpadTaskRecordService;
    private final BalanceBackofficeClient balanceBackofficeClient;
    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final GetExcessMoney getExcessMoney;

    public void execute(HoldLimitReservationReleaseCommand command) {
       switch (command.reservationReleaseReason()) {
           case ADDRESS_CHANGE -> {
               log.info("Releasing all reservations for profileId {} due to address change", command.profileId());
               releaseAllReservationsForProfile(command.profileId());
           }
           case BELOW_HOLD_LIMIT -> {
               releaseReservationsBelowThreshold(command.profileId());
           }
           default -> log.warn("Unknown reservation release reason for profileId {}: {}", command.profileId(), command.reservationReleaseReason());
       }
    }

    private void releaseAllReservationsForProfile(Long profileId) {
        launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId)
            .forEach(task -> releaseReservationAndCloseLaunchpadTask(profileId, task.getBalanceReservationId(), task.getId()));
    }

    private void releaseReservationsBelowThreshold(Long profileId) {
        List<LaunchpadTask> reservationsToRelease = reservationsToRelease(profileId);
        releaseReservations(reservationsToRelease);
    }

    private List<LaunchpadTask> reservationsToRelease(Long profileId) {
        List<LaunchpadTask> openLaunchpadTasks = launchpadTaskRecordService.getAllOpenLaunchpadTaskForProfileId(profileId);
        List<LaunchpadTask> reservationsToRelease = new ArrayList<>();
        List<MoneyValue> reservationAmounts = new ArrayList<>();

        for (LaunchpadTask launchpadTask : openLaunchpadTasks) {
            MoneyValue amount = getReservationAmount(launchpadTask.getBalanceReservationId());
            reservationAmounts.add(amount);
            if (canReleaseReservation(profileId, reservationAmounts)) {
                reservationsToRelease.add(launchpadTask);
            } else {
                // Can improve this by removing the last added amount if we can't release the reservation and continuing through the loop to find all the reservations that can be released
                // reservationAmounts.remove(amount);
                break;
            }
        }
        return reservationsToRelease;
    }

    private void releaseReservations(List<LaunchpadTask> launchpadTasks) {
        launchpadTasks.forEach(launchpadTask ->
            releaseReservationAndCloseLaunchpadTask(
                launchpadTask.getProfileId(),
                launchpadTask.getBalanceReservationId(),
                launchpadTask.getId()
            )
        );
    }

    private void releaseReservationAndCloseLaunchpadTask(Long profileId, Long balanceReservationId, Long launchpadTaskId) {
        balanceBackofficeClient.releaseReservation(profileId, balanceReservationId);
        launchpadTaskService.closeLaunchpadTask(launchpadTaskId, LaunchpadTaskClosingReason.RESERVATION_RELEASED);
    }

    private MoneyValue getReservationAmount(Long balanceReservationId) {
        WithdrawalResponse response = balanceClient.getBalanceReservation(balanceReservationId);
        return new MoneyValue(response.getAmount().getValue(), response.getAmount().getCurrency());
    }

    private boolean canReleaseReservation(Long profileId, List<MoneyValue> reservationAmounts) {
        return !getExcessMoney.willAmountBreachLimit(profileId, reservationAmounts);
    }
}

