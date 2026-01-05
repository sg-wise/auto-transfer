package com.transferwise.autotransfer.api.grouplimit;

import com.transferwise.autotransfer.config.security.policy.service.MmRuleExecutorPolicy;
import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequestMapping(path = {"/v1/profiles/{profileId}/group-limit"})
@Slf4j
@AllArgsConstructor
@SecurityPolicy(anyOf = {
    @AllOf(MmRuleExecutorPolicy.class)
})
public class GroupLimitController {

    private final GetGroupLimit getGroupLimit;

    @GetMapping("/{balanceId}")
    public ResponseEntity<MoneyHeldGroupLimitDto> getGroupLimit(
            @PathVariable Long profileId,
            @PathVariable Long balanceId) {

        log.info("Getting group limit for profileId: {} and balanceId: {}", profileId, balanceId);

        Optional<MoneyHeldGroupLimit> maybeGroupLimit = getGroupLimit.execute(profileId, balanceId);

        if (maybeGroupLimit.isEmpty()) {
            log.warn("No group limit found for profileId: {} and balanceId: {}", profileId, balanceId);
            return ResponseEntity.noContent().build();
        }

        MoneyHeldGroupLimit groupLimit = maybeGroupLimit.get();
        MoneyHeldGroupLimitDto dto = new MoneyHeldGroupLimitDto(
                groupLimit.groupLimit().groupType(),
                groupLimit.groupLimit().currency().getAlpha3Code(),
                groupLimit.groupLimit().amount(),
                groupLimit.moneyHeldInLimitCurrency()
        );

        return ResponseEntity.ok(dto);
    }
}
