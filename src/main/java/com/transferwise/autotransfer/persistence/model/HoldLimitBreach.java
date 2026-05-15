package com.transferwise.autotransfer.persistence.model;

import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.ProfileType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Entity representing a hold limit breach detection event.
 */
@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Table("hold_limit_breach")
public class HoldLimitBreach {

    @Id
    private Long id;

    private Long profileId;

    private Long userId;

    private BigDecimal breachAmount;

    private String breachCurrency;

    private BigDecimal limitAmount;

    private String limitCurrency;

    private Instant triggeredAt;

    private Instant deadline;

    private Country country;

    private ProfileType profileType;

    private BreachTriggerType triggerType;

    private Long sourceTransferId;

    private Long sourceBalanceId;

    private Long sourceBalanceGroupId;

    private Instant closedAt;

    private BreachClosingReason closingReason;

    private ControlName controlName;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    @Version
    private Long version;
}