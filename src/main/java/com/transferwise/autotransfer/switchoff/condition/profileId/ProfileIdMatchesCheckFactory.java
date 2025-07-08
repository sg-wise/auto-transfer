package com.transferwise.autotransfer.switchoff.condition.profileId;

import com.transferwise.switchoff.condition.ConditionFactory;
import com.transferwise.switchoff.error.ValidationException;
import org.springframework.stereotype.Component;

import java.util.Set;

import static com.transferwise.switchoff.condition.ConditionFactoryValidationUtil.validateEntriesNotNull;
import static com.transferwise.switchoff.condition.ConditionFactoryValidationUtil.validateNeitherNullNorEmpty;

@Component
public class ProfileIdMatchesCheckFactory implements ConditionFactory<ProfileIdMatchesConditionParameters> {
    public static final String TYPE_NAME ="PROFILE_ID_MATCHES";

    @Override
    public String getType() {
        return TYPE_NAME;
    }

    @Override
    public Class<ProfileIdMatchesConditionParameters> getTargetClass() {
        return ProfileIdMatchesConditionParameters.class;
    }

    @Override
    public void validate(ProfileIdMatchesConditionParameters parameters) throws ValidationException {
        Set<Long> profileIds = parameters.getProfileIds();
        validateNeitherNullNorEmpty(profileIds, "profileIds");
        validateEntriesNotNull(profileIds, "profileIds");
    }

    @Override
    public ProfileIdMatchesCondition create(ProfileIdMatchesConditionParameters parameters) {
        return new ProfileIdMatchesCondition(parameters.getProfileIds());
    }
}
