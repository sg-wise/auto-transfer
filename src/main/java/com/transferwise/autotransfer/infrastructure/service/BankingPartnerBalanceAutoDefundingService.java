package com.transferwise.autotransfer.infrastructure.service;

import static com.transferwise.autotransfer.client.quote.QuoteClient.QuoteResponse;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.payin.BalanceFundingRequest;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.quote.QuoteClient;
import com.transferwise.autotransfer.client.transfer.PublicTransferClient;
import com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding.PartnerAutoDefundMetrics;
import com.transferwise.autotransfer.model.AutoDefundPartnerConfig;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferCreationCommand;
import com.transferwise.publictransfer.api.TransferMetadata;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class BankingPartnerBalanceAutoDefundingService {

    private static final String DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE = "DEFUNDING";

    @Qualifier("non-cached")
    private final BalanceClient balanceClient;
    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final QuoteClient quoteClient;
    private final PublicTransferClient publicTransferClient;
    private final PayinServiceClient payinServiceClient;
    private final SessionBalanceFundingToggle sessionBalanceFundingToggle;
    private final NotificationService notificationService;
    private final PartnerAutoDefundMetrics partnerAutoDefundMetrics;
    private final ISystemOptionService systemOptionService;

    public void execute(AutoDefundPartnerConfig partnerConfig, UUID indempotencyId, Long balanceId) {
        log.info("Attempting balance auto-defunding process for partner {}", partnerConfig.partnerId());
        Long profileId = partnerConfig.profileId();

        BalanceValue balance = getBalanceOrThrow(profileId, balanceId);
        BigDecimal defundingThreshold = partnerConfig.balanceIdToDefundThreshold().get(balanceId);
        BigDecimal currentBalance = balance.getAmount().getValue();
        SiteCurrency currency = balance.getCurrency();

        if (!isDefundingRequired(currentBalance, defundingThreshold)) {
            log.info("Balance for partner {} is at or below defunding threshold, no defunding required.", partnerConfig.partnerId());
            partnerAutoDefundMetrics.incrementUnnecessaryDefundingViaThreshold(partnerConfig.partnerId(), balanceId);
            return;
        }
        BigDecimal amountToDefund = calculateDefundAmount(currentBalance, defundingThreshold);
        processDefunding(partnerConfig, profileId, balanceId, currency, amountToDefund, indempotencyId);
    }

    private BalanceValue getBalanceOrThrow(Long profileId, Long balanceId) {
        return balanceClient.getBalance(profileId, balanceId)
                .orElseThrow(() -> new IllegalStateException(
                        String.format("Balance not found for profileId=%s, balanceId=%s", profileId, balanceId)));
    }

    private boolean isDefundingRequired(BigDecimal currentBalance, BigDecimal defundingThreshold) {
        return currentBalance.compareTo(defundingThreshold) > 0;
    }

    private BigDecimal calculateDefundAmount(BigDecimal currentBalance, BigDecimal defundingThreshold) {
        return currentBalance.subtract(defundingThreshold);
    }

    private void processDefunding(AutoDefundPartnerConfig partnerConfig, Long profileId, Long balanceId,
                                 SiteCurrency currency, BigDecimal amountToDefund, UUID indempotencyId) {
        try {
            Profile profile = getProfile(profileId);
            Long recipientId = partnerConfig.balanceIdToRecipientId().get(balanceId);

            // TODO -- it's possible we need to do some recipient <> profile ownership validation like in ExcessMoneyTransferPipeline

            QuoteResponse quoteResponse = createQuote(currency, amountToDefund, profile);
            PublicTransferDto transfer = createTransfer(quoteResponse, recipientId, profile.getUserId(),
                                                        partnerConfig.partnerId(), indempotencyId);

            var fundingRequest = BalanceFundingRequest.builder()
                .transferId(transfer.getId())
                .profileId(profileId)
                .payinSessionId(transfer.getPayinSessionId())
                .build();
            if (sessionBalanceFundingToggle.isEnabled(profileId)) {
                payinServiceClient.processBalancePayin(fundingRequest);
            } else {
                payinServiceClient.makePayment(fundingRequest);
            }

            notifySuccessSlack(transfer.getSourceValue(), currency, profileId, recipientId, transfer.getId());

            partnerAutoDefundMetrics.incrementSuccessfulDefundingCompleted(partnerConfig.partnerId(), balanceId);
            log.info("Defunding transfer {} completed successfully for partner {}", transfer.getId(), partnerConfig.partnerId());
        } catch (Exception e) {
            partnerAutoDefundMetrics.incrementDefundFlowFailed(partnerConfig.partnerId(), balanceId);
            log.error("Failed to process defunding for partner={}", partnerConfig.partnerId(), e);
            throw new IllegalStateException("Defunding process failed", e);
        }
    }

    private Profile getProfile(Long profileId) {
        Profile profile = profileClient.getProfileById(profileId);
        if (profile == null) {
            throw new IllegalStateException(String.format("Profile not found for ID: %s", profileId));
        }
        return profile;
    }

    private QuoteResponse createQuote(SiteCurrency currency, BigDecimal amount, Profile profile) {
        return quoteClient.newQuote(currency, currency, amount, profile);
    }

    private PublicTransferDto createTransfer(QuoteResponse quoteResponse, Long recipientId,
                                           Long userId, String partnerId, UUID indempotencyId) {
        TransferCreationCommand command = buildTransferCreationCommand(quoteResponse, recipientId, userId, partnerId);
        return publicTransferClient.createTransfer(command, indempotencyId);
    }

    private TransferCreationCommand buildTransferCreationCommand(QuoteResponse quoteResponse, Long recipientId, Long userId, String partnerId) {
        TransferCreationCommand transferCreationCommand = new TransferCreationCommand();
        transferCreationCommand.setQuoteUuid(quoteResponse.getId());
        transferCreationCommand.setRecipientId(recipientId);
        transferCreationCommand.setUserId(userId);
        transferCreationCommand.setPaymentReference(getPaymentReference());

        transferCreationCommand.setTransferMetadata(TransferMetadata.builder()
            .clientId(partnerId)
            .build());

        return transferCreationCommand;
    }

    private String getPaymentReference() {
        String reference = systemOptionService.getStringValue(
            SystemOptions.AUTO_DEFUND_PAYMENT_REFERENCE,
            DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE
        );
        if (reference == null || reference.isBlank()) {
            return DEFAULT_AUTO_DEFUND_PAYMENT_REFERENCE;
        }
        return reference;
    }

    private void notifySuccessSlack(BigDecimal amount, SiteCurrency currency, Long profileId, Long recipientId, Long transferId) {
        String slackMessage = String.format(
            "Partner balance auto defunding transfer %d of %s %s to recipient %d created for profile %d",
            transferId,
            formatMoneyForSlack(amount),
            currency.getCode(),
            recipientId,
            profileId);
        notificationService.notify(slackMessage);
        }

    public static BigDecimal formatMoneyForSlack(BigDecimal bd) {
        return bd.setScale(2, RoundingMode.UP);
    }
}
