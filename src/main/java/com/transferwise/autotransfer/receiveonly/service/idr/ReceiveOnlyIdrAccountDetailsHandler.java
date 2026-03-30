package com.transferwise.autotransfer.receiveonly.service.idr;

import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.receiveonly.service.PieceOfEvidenceStateChangePublisher;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountDetailsHandler;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceState;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType;
import com.transferwise.verification.evidence.client.api.VerificationMethod;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReceiveOnlyIdrAccountDetailsHandler extends ReceiveOnlyAccountDetailsHandler {
    private static final AccountDetailsType SUPPORTED_ACCOUNT_TYPE =
            AccountDetailsType.IndonesianLocal;
    private final PieceOfEvidenceStateChangePublisher pieceOfEvidenceStateChangePublisher;

    @Override
    public boolean canHandle(SiteCurrency currency, String accountDetailsType) {
        return currency == SiteCurrency.IDR && accountDetailsType.equals(SUPPORTED_ACCOUNT_TYPE.name());
    }

    @Override
    public void validateAccountDetails(CreateReceiveOnlyAccountRequest request, Profile profile) {
        // Name validation is intentionally skipped for the Friends & Family launch.
        // Once F&F is complete and we have validated the name matching logic in production,
        // we should re-enable this check.
    }

    @Override
    public void postCreateAccount(Long profileId) {
        pieceOfEvidenceStateChangePublisher.publish(
                profileId,
                PieceOfEvidenceType.INDONESIA_RECEIVE_BANK_ACCOUNT,
                PieceOfEvidenceState.IDENTIFIED,
                VerificationMethod.USER);
    }

    @Override
    public void postDeactivateAccount(Long profileId) {
        pieceOfEvidenceStateChangePublisher.publish(
                profileId,
                PieceOfEvidenceType.INDONESIA_RECEIVE_BANK_ACCOUNT,
                PieceOfEvidenceState.NO_DATA,
                VerificationMethod.USER);
    }
}
