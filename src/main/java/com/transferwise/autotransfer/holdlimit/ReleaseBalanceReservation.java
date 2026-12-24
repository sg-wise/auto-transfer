package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.client.balancebackoffice.ReservationReleaseStatus;
import com.wise.balance.interfaces.vo.TransactionStateValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReleaseBalanceReservation {

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    private final BalanceBackofficeClient balanceBackofficeClient;

    public ReservationReleaseStatus release(Long profileId, Long balanceReservationId) {
        var reservation = balanceClient.getBalanceReservation(balanceReservationId);
        if (reservation == null) {
            throw new IllegalStateException("Balance reservation not found for balanceReservationId: " + balanceReservationId);
        }
        if (TransactionStateValue.COMPLETED.name().equals(reservation.getState())) {
            log.info("Reservation {} for profile {} is already completed", balanceReservationId, profileId);
            return ReservationReleaseStatus.COMPLETED;
        }
        return balanceBackofficeClient.releaseReservation(profileId, balanceReservationId);
    }
}
