package com.transferwise.autotransfer.api.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import lombok.NonNull;

public record HoldLimitBreachTransformCommand(@NonNull HoldLimitBreach holdLimitBreach) {
}
