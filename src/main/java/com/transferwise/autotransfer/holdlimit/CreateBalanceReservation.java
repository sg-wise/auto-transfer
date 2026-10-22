package com.transferwise.autotransfer.holdlimit;

import com.transferwise.autotransfer.client.balancebackoffice.BalanceBackofficeClient;
import com.transferwise.autotransfer.client.balancebackoffice.ReservationRequest;
import com.transferwise.fx.payment.SiteCurrency;
import com.wise.balance.interfaces.vo.MoneyValue;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service("holdLimitCreateBalanceReservation")
@RequiredArgsConstructor
public class CreateBalanceReservation {

    private static final String RESERVATION_REASON = "HOLD_LIMIT_REMEDIATION";
    private static final String TICKET_URL = "https://transferwise.atlassian.net/browse/ARC-428";

    private final BalanceBackofficeClient balanceBackofficeClient;

    public Long reserve(
        Long profileId,
        Long balanceId,
        Long groupId,
        List<Long> allowedBalanceIds,
        SiteCurrency reservationCurrency,
        BigDecimal reservationAmount,
        String reservationIdempotencyId
    ) {
        ReservationRequest reservationRequest = buildReservationRequest(
            balanceId,
            groupId,
            allowedBalanceIds,
            reservationAmount,
            reservationCurrency
        );
        UUID reservationUUID = UUID.nameUUIDFromBytes(
            ("hold-limit-balance-reservation-" + reservationIdempotencyId).getBytes(StandardCharsets.UTF_8)
        );
        return balanceBackofficeClient.createReservation(profileId, reservationRequest, reservationUUID).balanceTransactionId();
    }

    private ReservationRequest buildReservationRequest(
        Long balanceId,
        Long groupId,
        List<Long> allowedBalanceIds,
        BigDecimal reservationAmount,
        SiteCurrency reservationCurrency
    ) {
        List<Long> allowedBalanceIdsForReservation;
        if (allowedBalanceIds != null && !allowedBalanceIds.isEmpty()) {
            allowedBalanceIdsForReservation = allowedBalanceIds;
        } else if (balanceId != null) {
            allowedBalanceIdsForReservation = List.of(balanceId);
        } else {
            throw new IllegalArgumentException("at least one of balanceId or allowedBalanceIds should be provided");
        }
        return ReservationRequest.builder()
            .amount(new MoneyValue(reservationAmount, reservationCurrency))
            .overdraftAllowed(false)
            .ignoreConversionFee(false)
            .reason(RESERVATION_REASON)
            .ticketUrl(TICKET_URL)
            .allowedSources(List.of())
            .disallowedSources(List.of())
            .allowedBalanceIds(allowedBalanceIdsForReservation)
            .groupId(groupId)
            .productName(null)
            .productReferenceId(null)
            .skipLimitCheck(true) // Skip limit check to avoid triggering flow cap limit check on CLS
            .build();
    }
}
