package com.transferwise.autotransfer.receiveonly.service.idr;

import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.account.interfaces.v2.parameters.create.CreateAccountRequestConfiguration;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountError;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.receiveonly.service.PieceOfEvidenceStateChangePublisher;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountDetailsHandler;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountValidationException;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.BusinessProfile;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.profile.interfaces.ProfileType;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceState;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType;
import com.transferwise.verification.evidence.client.api.VerificationMethod;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyIdrAccountDetailsHandler extends ReceiveOnlyAccountDetailsHandler {
    private static final AccountDetailsType SUPPORTED_ACCOUNT_TYPE = AccountDetailsType.IndonesianLocal;
    static final String NAME_PATH = "account/details/fullName";
    static final String NAME_MISMATCH_CODE = "validation.failure.name.mismatch";
    private static final String PROFILE_TYPE_PATH = "profile/type";
    private static final String PROFILE_DATA_PATH = "profile/data";
    private static final String PROFILE_TYPE_NOT_SUPPORTED_CODE = "NOT_SUPPORTED";
    private static final String PROFILE_DATA_MISSING_CODE = "PROFILE_DATA_MISSING";
    private static final String SOLE_TRADER_COMPANY_TYPE = "SOLE_TRADER";

    @Qualifier("cached") private final ProfileClient profileClient;
    private final PieceOfEvidenceStateChangePublisher pieceOfEvidenceStateChangePublisher;

    @Override
    public boolean canHandle(SiteCurrency currency, String accountDetailsType) {
        return currency == SiteCurrency.IDR && accountDetailsType.equals(SUPPORTED_ACCOUNT_TYPE.name());
    }

    @Override
    public CreateAccountRequestConfiguration getCreateAccountRequestConfiguration() {
        return CreateAccountRequestConfiguration.builder()
                .enableNonBlockingConfirmations(true)
                .build();
    }

    @Override
    public void validateAccountDetails(CreateReceiveOnlyAccountRequest request, Profile profile) {
        log.info("[IDR] Starting account validation for profile {}", profile.getId());
        if (!(profile instanceof BusinessProfile businessProfile)
                || !SOLE_TRADER_COMPANY_TYPE.equals(businessProfile.getCompanyType())) {
            log.info("[IDR] Profile {} is not a sole trader, blocking IDR receive-only account creation", profile.getId());
            throw new ReceiveOnlyAccountValidationException(
                CreateReceiveOnlyAccountError.builder()
                    .fieldValidationErrors(List.of(
                        CreateReceiveOnlyAccountError.FieldValidationError.builder()
                            .path(PROFILE_TYPE_PATH)
                            .code(PROFILE_TYPE_NOT_SUPPORTED_CODE)
                            .build()
                    ))
                    .build()
            );
        }
        var personalProfile = profileClient.getUserProfiles(businessProfile.getUserId()).stream()
                .filter(p -> p.getType() == ProfileType.PERSONAL)
                .map(PersonalProfile.class::cast)
                .findFirst()
                .orElse(null);
        if (personalProfile == null) {
            log.warn("[IDR] Sole trader profile {} has no personal profile, blocking IDR receive-only account creation", businessProfile.getId());
            throw new ReceiveOnlyAccountValidationException(
                CreateReceiveOnlyAccountError.builder()
                    .fieldValidationErrors(List.of(
                        CreateReceiveOnlyAccountError.FieldValidationError.builder()
                            .path(PROFILE_DATA_PATH)
                            .code(PROFILE_DATA_MISSING_CODE)
                            .build()
                    ))
                    .build()
            );
        }
        var firstName = personalProfile.getFirstName();
        var lastName = personalProfile.getLastName();
        if (firstName == null || firstName.isBlank() || lastName == null || lastName.isBlank()) {
            log.warn("[IDR] Personal profile for sole trader {} has incomplete name data, blocking IDR receive-only account creation", businessProfile.getId());
            throw new ReceiveOnlyAccountValidationException(
                CreateReceiveOnlyAccountError.builder()
                    .fieldValidationErrors(List.of(
                        CreateReceiveOnlyAccountError.FieldValidationError.builder()
                            .path(PROFILE_DATA_PATH)
                            .code(PROFILE_DATA_MISSING_CODE)
                            .build()
                    ))
                    .build()
            );
        }
        var nameMatches = (firstName + " " + lastName).equalsIgnoreCase(request.getName())
                || (lastName + " " + firstName).equalsIgnoreCase(request.getName());
        if (!nameMatches) {
            log.info("[IDR] Name mismatch for sole trader profile {}", businessProfile.getId());
            throw new ReceiveOnlyAccountValidationException(
                CreateReceiveOnlyAccountError.builder()
                    .fieldValidationErrors(List.of(
                        CreateReceiveOnlyAccountError.FieldValidationError.builder()
                            .path(NAME_PATH)
                            .code(NAME_MISMATCH_CODE)
                            .build()
                    ))
                    .build()
            );
        }
        log.info("[IDR] Validation passed for profile {}", businessProfile.getId());
    }

    @Override
    public void postCreateAccount(Long profileId) {
        log.info("[IDR] Publishing IDENTIFIED evidence for profile {}", profileId);
        pieceOfEvidenceStateChangePublisher.publish(
                profileId,
                PieceOfEvidenceType.INDONESIA_RECEIVE_BANK_ACCOUNT,
                PieceOfEvidenceState.IDENTIFIED,
                VerificationMethod.USER);
    }

    @Override
    public void postDeactivateAccount(Long profileId) {
        log.info("[IDR] Publishing NO_DATA evidence for profile {}", profileId);
        pieceOfEvidenceStateChangePublisher.publish(
                profileId,
                PieceOfEvidenceType.INDONESIA_RECEIVE_BANK_ACCOUNT,
                PieceOfEvidenceState.NO_DATA,
                VerificationMethod.USER);
    }
}
