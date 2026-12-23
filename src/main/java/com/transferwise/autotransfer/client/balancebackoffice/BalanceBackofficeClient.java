package com.transferwise.autotransfer.client.balancebackoffice;

import java.util.UUID;

public interface BalanceBackofficeClient {

    ReservationResponse createReservation(Long profileId, ReservationRequest createReservationCommand, UUID idempotenceUUID);

    ReservationReleaseStatus releaseReservation(Long profileId, Long balanceTransactionId);
}
