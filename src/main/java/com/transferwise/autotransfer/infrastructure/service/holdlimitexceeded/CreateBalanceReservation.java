package com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded;


import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.client.balancebackoffice.ReservationRequest;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.vo.MoneyValue;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

// This file should no longer be independently modified as it will be deprecated after migration to CLS.
// Until then, make sure to make changes in same name file in holdlimit package as well
@Service
@AllArgsConstructor
@Slf4j
public class CreateBalanceReservation {

    private static final String RESERVATION_REASON = "HOLD_LIMIT_REMEDIATION";
    private static final String TICKER_URL = "https://transferwise.atlassian.net/browse/AMAT-1528";

    private final BalanceBackofficeClient balanceBackofficeClient;

    public Long reserve(Long profileId, Long depositEventBalanceId, Long depositEventGroupId, SiteCurrency reservationCurrency, BigDecimal reservationAmount, String reservationIdempotencyId) {
        ReservationRequest reservationRequest = buildReservationRequest(depositEventBalanceId, depositEventGroupId, reservationAmount, reservationCurrency);
        UUID reservationUUID = UUID.nameUUIDFromBytes(("auto-transfer-balance-reservation-" + reservationIdempotencyId).getBytes());
        try {
            return balanceBackofficeClient.createReservation(profileId, reservationRequest, reservationUUID).balanceTransactionId();
        } catch (Exception e) {
            throw new BalanceReservationFailedException("Failed to create balance reservation:" + e.getMessage() + "for profileId: " + profileId);
        }
    }

    private ReservationRequest buildReservationRequest(Long depositEventBalanceId, Long depositEventGroupId, BigDecimal reservationAmount, SiteCurrency reservationCurrency) {
        List<Long> allowedBalanceId = depositEventBalanceId != null ? List.of(depositEventBalanceId) : List.of();
        return ReservationRequest.builder()
            .amount(new MoneyValue(reservationAmount, reservationCurrency))
            .overdraftAllowed(false)
            .ignoreConversionFee(false)
            .reason(RESERVATION_REASON)
            .ticketUrl(TICKER_URL)
            .allowedSources(List.of())
            .disallowedSources(List.of())
            .allowedBalanceIds(allowedBalanceId)
            .groupId(depositEventGroupId)
            .productName(null)
            .productReferenceId(null)
            .skipLimitCheck(true) // Skip limit check to avoid triggering flow cap limit check on CLS
            .build();
    }

}
