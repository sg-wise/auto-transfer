package com.transferwise.autotransfer.model;

import reactor.util.annotation.NonNull;

public record TransferFromBalanceReservationCommand(@NonNull Long profileId, @NonNull Long recipientId, @NonNull Long balanceReservationId){

}
