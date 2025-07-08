package com.transferwise.autotransfer.switchoff.condition.profileId;

import com.transferwise.switchoff.condition.ConditionParameters;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProfileIdMatchesConditionParameters implements ConditionParameters {
    private Set<Long> profileIds;
}
