package com.transferwise.autotransfer.receiveonly.service.hkd;

import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountError;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.receiveonly.service.PieceOfEvidenceStateChangePublisher;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountDetailsHandler;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountValidationException;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceState;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType;
import com.transferwise.verification.evidence.client.api.VerificationMethod;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ReceiveOnlyHkdAccountDetailsHandler extends ReceiveOnlyAccountDetailsHandler {
    private static final String NAME_PATH = "account/details/fullName";
    private static final String NAME_MISMATCH_CODE = "validation.failure.name.mismatch";

    // TODO: add another class for supporting FPS ID too
    private static final AccountDetailsType SUPPORTED_ACCOUNT_TYPE = AccountDetailsType.HongKongLocal;

    private final PieceOfEvidenceStateChangePublisher pieceOfEvidenceStateChangePublisher;

    @Override
    public boolean canHandle(SiteCurrency currency, String accountDetailsType) {
        return currency == SiteCurrency.HKD && accountDetailsType.equals(SUPPORTED_ACCOUNT_TYPE.name());
    }

    @Override
    public void validateAccountDetails(CreateReceiveOnlyAccountRequest createReceiveOnlyAccountRequest, Profile profile) {
        List<CreateReceiveOnlyAccountError.FieldValidationError> fieldValidationErrors = new ArrayList<>();

        if (!profile.getFullName().equalsIgnoreCase(createReceiveOnlyAccountRequest.getName())) {
            fieldValidationErrors.add(
                CreateReceiveOnlyAccountError.FieldValidationError.builder()
                    .path(NAME_PATH)
                    .code(NAME_MISMATCH_CODE)
                    .build()
            );
        }

        if (!fieldValidationErrors.isEmpty()) {
            throw new ReceiveOnlyAccountValidationException(
                CreateReceiveOnlyAccountError.builder()
                    .fieldValidationErrors(fieldValidationErrors)
                    .build()
            );
        }
    }

    @Override
    public void postCreateAccount(Long profileId, CreateReceiveOnlyAccountRequest createReceiveOnlyAccountRequest) {
        pieceOfEvidenceStateChangePublisher.publish(
            profileId,
            PieceOfEvidenceType.HONG_KONG_RECEIVE_BANK_ACCOUNT,
            PieceOfEvidenceState.VERIFIED,
            VerificationMethod.USER
        );
    }

    @Override
    public void postDeactivateAccount(Long profileId) {
        pieceOfEvidenceStateChangePublisher.publish(
            profileId,
            PieceOfEvidenceType.HONG_KONG_RECEIVE_BANK_ACCOUNT,
            PieceOfEvidenceState.NO_DATA,
            VerificationMethod.USER
        );
    }

}
