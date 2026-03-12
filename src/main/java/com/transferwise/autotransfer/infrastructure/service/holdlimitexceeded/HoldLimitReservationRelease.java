package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import com.wise.balance.interfaces.response.WithdrawalResponse;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Slf4j
@AllArgsConstructor
public class HoldLimitReservationRelease {

    private final HoldLimitBreachService holdLimitBreachService;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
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
        holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId)
            .forEach(task -> releaseReservationAndCloseHoldLimitBreach(profileId, task.getBalanceReservationId(), task.getId()));
    }

    private void releaseReservationsBelowThreshold(Long profileId) {
        List<HoldLimitBreach> reservationsToRelease = reservationsToRelease(profileId);
        releaseReservations(reservationsToRelease);
    }

    private List<HoldLimitBreach> reservationsToRelease(Long profileId) {
        List<HoldLimitBreach> openHoldLimitBreach = holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(profileId);
        List<HoldLimitBreach> reservationsToRelease = new ArrayList<>();
        List<MoneyValue> reservationAmounts = new ArrayList<>();

        for (HoldLimitBreach holdLimitBreach : openHoldLimitBreach) {
            MoneyValue amount = getReservationAmount(holdLimitBreach.getBalanceReservationId());
            reservationAmounts.add(amount);
            if (canReleaseReservation(profileId, reservationAmounts)) {
                reservationsToRelease.add(holdLimitBreach);
            } else {
                // Can improve this by removing the last added amount if we can't release the reservation and continuing through the loop to find all the reservations that can be released
                // reservationAmounts.remove(amount);
                break;
            }
        }
        return reservationsToRelease;
    }

    private void releaseReservations(List<HoldLimitBreach> holdLimitBreaches) {
        holdLimitBreaches.forEach(holdLimitBreach ->
            releaseReservationAndCloseHoldLimitBreach(
                holdLimitBreach.getProfileId(),
                holdLimitBreach.getBalanceReservationId(),
                holdLimitBreach.getId()
            )
        );
    }

    private void releaseReservationAndCloseHoldLimitBreach(Long profileId, Long balanceReservationId, Long holdLimitBreachId) {
        balanceBackofficeClient.releaseReservation(profileId, balanceReservationId);
        holdLimitBreachService.closeHoldLimitBreachTask(holdLimitBreachId, HoldLimitBreachClosingReason.RESERVATION_RELEASED);
    }

    private MoneyValue getReservationAmount(Long balanceReservationId) {
        WithdrawalResponse response = balanceClient.getBalanceReservation(balanceReservationId);
        return new MoneyValue(response.getAmount().getValue(), response.getAmount().getCurrency());
    }

    private boolean canReleaseReservation(Long profileId, List<MoneyValue> reservationAmounts) {
        return !getExcessMoney.willAmountBreachLimit(profileId, reservationAmounts);
    }
}

