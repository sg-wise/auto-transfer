package com.transferwise.autotransfer.api.holdlimitexceeded;

import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreach;
import com.transferwise.autotransfer.persistence.model.holdlimitexceeded.HoldLimitBreachClosingReason;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class PublicHoldLimitBreachTransformer {
    public PublicHoldLimitBreach toPresentation(HoldLimitBreachTransformCommand holdLimitBreachTransformCommand) {
        HoldLimitBreach holdLimitBreach = holdLimitBreachTransformCommand.holdLimitBreach();
        return PublicHoldLimitBreach.builder()
            .id(holdLimitBreach.getId())
            .amount(holdLimitBreachTransformCommand.holdLimitBreach().getAmount())
            .currency(holdLimitBreachTransformCommand.holdLimitBreach().getCurrency())
            .profileId(holdLimitBreach.getProfileId())
            .updatedAt(holdLimitBreach.getUpdatedAt())
            .createdAt(holdLimitBreach.getCreatedAt())
            .closingReason(holdLimitBreach.getClosingReason() != null ? getPublicClosingReason(holdLimitBreach.getClosingReason()): null)
            .state(getHoldLimitBreachState(holdLimitBreach))
            .build();
    }

    private PublicHoldLimitBreachClosingReason getPublicClosingReason(HoldLimitBreachClosingReason reason) {
        return switch(reason) {
            case RESERVATION_RELEASED -> PublicHoldLimitBreachClosingReason.AUTOMATICALLY_RESOLVED;
            case ONE_TIME_REFUND_TO_SPECIFIED_RECIPIENT -> PublicHoldLimitBreachClosingReason.MANUALLY_RESOLVED;
            default -> {
                log.info("Unmapped LaunchpadTask closing reason: {}", reason);
                yield null;
            }
        };
    }

    private PublicHoldLimitBreachState getHoldLimitBreachState(HoldLimitBreach launchpadTask) {
        return launchpadTask.getClosedAt() != null ? PublicHoldLimitBreachState.CLOSED: PublicHoldLimitBreachState.OPEN;
    }
}
