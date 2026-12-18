package com.transferwise.autotransfer.receiveonly.tasks;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.google.common.base.Preconditions;
import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.inrorchestrator.InrOrchestratorClientInt;
import com.transferwise.autotransfer.client.payin.BalanceFundingRequest;
import com.transferwise.autotransfer.client.payin.PayinServiceClient;
import com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle;
import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.client.verification.InternalVerificationClient;
import com.transferwise.autotransfer.model.notification.AmountInformationPayload;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.fx.verification.interfaces.model.VerifiableTransferDTO;
import com.transferwise.fx.verification.interfaces.model.transferpurpose.TransferPurposeDTO;
import com.transferwise.fx.verification.interfaces.model.transferpurposev2.SaveTransferPurposeCommand;
import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse;
import com.transferwise.inrorchestrator.interfaces.response.BaseResponse;
import com.transferwise.inrorchestrator.interfaces.response.PayoutInfoResponse;
import com.transferwise.payin.interfaces.attempt.PaymentAttemptResponse;
import com.transferwise.payin.interfaces.attempt.ResponseStatus;
import com.transferwise.profile.interfaces.Profile;
import com.transferwise.publictransfer.api.PublicTransferDto;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.publictransfer.api.TransferStatus;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.discount.client.domain.DiscountType;
import com.wise.discount.client.domain.discount.AssignmentDetailsDto;
import com.wise.discount.client.domain.discount.CreateFeeCreditDiscountCriteriaDto;
import com.wise.discount.client.domain.discount.CreateFeeCreditDto;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.util.Strings;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.AUTO_TRANSFER_PAYMENT_REF;
import static com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositProcessor.ProcessingEventType;
import static com.transferwise.autotransfer.receiveonly.tasks.ReceiveOnlyDepositTaskProcessor.FEE_CREDITS_FOR_FIRST_TRANSFER;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class IndiaReceiveOnlyProfileHandler extends DefaultReceiveOnlyProfileHandler {

    private final InrOrchestratorClientInt inrOrchestratorClient;
    private final AccountDetailsClient accountDetailsClient;
    private final SelfServiceClient selfServiceClient;
    private final NotificationService notificationService;
    private final ReceiveOnlyNotificationHandler notificationHandler;
    private final InternalVerificationClient verificationClient;
    private final PayinServiceClient payinServiceClient;
    private final SessionBalanceFundingToggle sessionBalanceFundingToggle;
    private final Features features;
    private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;
    private final AutoTransferRepository autoTransferRepository;
    private final ReceiveOnlyNotificationHandler receiveOnlyNotificationHandler;
    private final Set<TransferAttribute> TRANSFER_ATTRIBUTES =
        Set.of(new TransferAttribute(TransferAttributeType.USER_CANCELLATION.name(),
                TransferAttributeValue.FORBIDDEN.name()),
            new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(),
                TransferAttributeValue.RECEIVE_INR_TRANSFER.name()));

    private static final String SLACK_MESSAGE = "Empty recipient created for profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d>";
    private static final String SENDER_COUNTRY_HIGH_RISK_ERROR = "Sender country cannot be a high risk fatf country";
    private static final BigDecimal FEE_CREDIT_FOR_SMALL_TRANSFER_IN_POUNDS = new BigDecimal("2.5");
    private static final String FEE_CREDIT_NAMESPACE_UUID = "c642149a-ed5c-4392-b619-93be6d85a690";
    private static final String FEE_CREDIT_REASON = "Fee credit for first time small amount r.INR transfer";
    private static final String RECEIVE_INR_INVALID_DEPOSIT_AMOUNT = "receive-inr-invalid-deposit-amount";
    private static final String RECEIVE_INR_BLACKLISTED_CURRENCY = "receive-inr-blacklisted-currency";
    private static final String RECEIVE_INR_UNSUPPORTED_DEPOSIT_FLOW = "receive-inr-unsupported-deposit-flow";
    private static final String RECEIVE_INR_TRANSFER_CANCEL = "receive-inr-transfer-cancel";
    private static final String MINIMUM_AMOUNT_LIMIT_TYPE = "minimum";
    private static final String MAXIMUM_AMOUNT_LIMIT_TYPE = "maximum";

    public static final String RECEIVE_INR_PAYMENT_REFERENCE_COLLECTION = "receive-inr-payment-reference-collection";

    IndiaReceiveOnlyProfileHandler(AccountDetailsClient accountDetailsClient,
                                   @Qualifier("cached") InrOrchestratorClientInt inrOrchestratorClient,
                                   SelfServiceClient selfServiceClient, NotificationService notificationService,
                                   ReceiveOnlyNotificationHandler notificationHandler,
                                   InternalVerificationClient verificationClient, PayinServiceClient restPayinServiceClient,
                                   Features features, @Lazy ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService,
                                   AutoTransferRepository autoTransferRepository, ReceiveOnlyDefaultDepositLimitService depositLimitService,
                                   ReceiveOnlyNotificationHandler receiveOnlyNotificationHandler,
                                   SessionBalanceFundingToggle sessionBalanceFundingToggle) {

        super(accountDetailsClient, depositLimitService);
        this.inrOrchestratorClient = inrOrchestratorClient;
        this.accountDetailsClient = accountDetailsClient;
        this.selfServiceClient = selfServiceClient;
        this.notificationService = notificationService;
        this.notificationHandler = notificationHandler;
        this.verificationClient = verificationClient;
        this.payinServiceClient = restPayinServiceClient;
        this.features = features;
        this.receiveOnlyComplianceCheckService = receiveOnlyComplianceCheckService;
        this.autoTransferRepository = autoTransferRepository;
        this.receiveOnlyNotificationHandler = receiveOnlyNotificationHandler;
        this.sessionBalanceFundingToggle = sessionBalanceFundingToggle;
    }

    @Override
    public boolean handlesProfile(Profile profile) {
        return Country.IN == getProfileAddressCountry(profile);
    }

    @Override
    public Account getPayoutRecipient(Profile profile) {
        return getVerifiedBankAccountForProfile(profile.getId())
            .orElseGet(() -> logAndCreateEmptyAccount(profile));
    }

    @Override
    public Set<TransferAttribute> getAdditionalTransferAttributes(Profile profile) {
        return TRANSFER_ATTRIBUTES;
    }

    @Override
    public String getPaymentReference(DepositEvent depositEvent) {
        var payoutInfo = fetchPayoutInfo(depositEvent);
        var senderName = payoutInfo
            .filter(BaseResponse::isSuccessful)
            .filter(payoutInfoResponse -> StringUtils.isNotBlank(payoutInfoResponse.getSenderName()))
            .map(PayoutInfoResponse::getSenderName);
        var paymentReference = payoutInfo
            .filter(BaseResponse::isSuccessful)
            .filter(payoutInfoResponse -> StringUtils.isNotBlank(payoutInfoResponse.getPaymentReference()))
            .map(PayoutInfoResponse::getPaymentReference);

        var finalPaymentReference = AUTO_TRANSFER_PAYMENT_REF;
        if (senderName.isPresent()) {
            finalPaymentReference = senderName.get();
        }
        if (paymentReference.isPresent()) {
            finalPaymentReference += " " + paymentReference.get();
        }

        return finalPaymentReference.trim();
    }

    @Override
    public void postProcessTransfer(DepositEvent depositEvent, PublicTransferDto createdTransfer) {
        var createdTransferId = createdTransfer.getId();
        var payoutInfo = fetchPayoutInfo(depositEvent);

        // temporarily using feature to control rollout (which will be either enabled or disabled)
        var isReceiveInrPaymentReferenceCollectionEnabled = isReceiveInrPaymentReferenceCollectionEnabled(depositEvent.getProfileId());

        try {
            if (isReceiveInrPaymentReferenceCollectionEnabled) {
                payoutInfo.ifPresent(payoutInfoResponse -> updateTransferPurpose(createdTransfer, payoutInfoResponse,
                    depositEvent.getProfileId()));

                if (shouldOpenSelfServiceNew(payoutInfo.orElse(null))) {
                    selfServiceClient.openSelfServiceCase(
                        createdTransferId,
                        SelfServiceClient.Type.MISSING_PAYMENT_REQUEST,
                        new MissingPaymentRequestPayloadDto(depositEvent.getChannel().getReferenceId()));
                    notificationHandler.sendSelfServiceNotification(depositEvent, createdTransfer,
                        getVerifiedBankAccountForProfile(depositEvent.getProfileId()).orElse(null));
                    log.info("[payment-ref-collection] self service created for profileId={}, payoutTransferId={}", depositEvent.getProfileId(), createdTransferId);
                } else {
                    try {
                        var depositTransferId = ReceiveOnlyUtil.getTransferIdFromDepositEvent(depositEvent).orElseThrow(
                            () -> new IllegalArgumentException(
                                "Unable to retrieve deposit transfer id from event for profileId= " + depositEvent.getProfileId())
                        );

                        var linkTransferToPaymentReferenceResponse = inrOrchestratorClient.linkTransferToPaymentReference(createdTransferId,
                            depositTransferId);
                        Preconditions.checkArgument(
                            linkTransferToPaymentReferenceResponse.isPresent() && Boolean.TRUE.equals(linkTransferToPaymentReferenceResponse.get()),
                            "Unable to link transfer to payment reference for profileId=" + depositEvent.getProfileId() + " and transferId="
                                + createdTransferId);
                        var senderName = payoutInfo.map(PayoutInfoResponse::getSenderName).orElse(Strings.EMPTY);
                        notificationHandler.sendBorderlessDepositNotification(depositEvent, createdTransfer,
                            getVerifiedBankAccountForProfile(depositEvent.getProfileId()).orElse(null), senderName);

                        if (TransferStatus.INCOMING_PAYMENT_WAITING.equals(createdTransfer.getStatus())) {
                            payForTransferUsingBalance(createdTransfer, depositEvent.getProfileId());
                            log.info("[payment-ref-collection] payment made for profileId={}, payoutTransferId={}", depositEvent.getProfileId(), createdTransferId);
                        }
                    } finally {
                        // set up check to run 1 min after since no SS was created and transfer was funded
                        receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(depositEvent.getProfileId(), ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(),
                            UUID.nameUUIDFromBytes(createdTransferId.toString().getBytes()), ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER);
                    }
                }
            } else {
                // this code block will be removed after rollout
                if (shouldOpenSelfService(payoutInfo.orElse(null))) {
                    selfServiceClient.openSelfServiceCase(
                        createdTransferId,
                        SelfServiceClient.Type.MISSING_PAYMENT_REQUEST,
                        new MissingPaymentRequestPayloadDto(depositEvent.getChannel().getReferenceId()));
                    notificationHandler.sendSelfServiceNotification(depositEvent, createdTransfer,
                        getVerifiedBankAccountForProfile(depositEvent.getProfileId()).orElse(null));
                } else {
                    payoutInfo.ifPresent(payoutInfoResponse -> updateTransferPurpose(createdTransfer, payoutInfoResponse,
                        depositEvent.getProfileId()));
                    var senderName = payoutInfo.map(PayoutInfoResponse::getSenderName).orElse(Strings.EMPTY);
                    notificationHandler.sendBorderlessDepositNotification(depositEvent, createdTransfer,
                        getVerifiedBankAccountForProfile(depositEvent.getProfileId()).orElse(null), senderName);
                }
            }
        } catch (Exception ex) {
            log.error("Error post-processing auto-transfer created transfer with id {}", createdTransferId, ex);
        }
    }

    @Override
    public Optional<CreateFeeCreditDto> getFeeCredit(DepositEvent depositEvent, Profile profile) {
        if (!isEligibleForFirstTimeFeeCredit(profile)) {
            return Optional.empty();
        }

        return Optional.of(createFeeCreditRequest(profile));
    }

    @Override
    public boolean shouldFundTransfer(DepositEvent depositEvent, PublicTransferDto createdTransfer) {
        // temporarily using feature to control rollout (which will be either enabled or disabled)
        // this code block will be removed after rollout
        return !isReceiveInrPaymentReferenceCollectionEnabled(depositEvent.getProfileId()) &&
            super.shouldFundTransfer(depositEvent, createdTransfer);
    }

    // NOTE: Fetching target currency limits since the DepositAmount checks are run against the targetValue.
    @Override
    public Optional<BorderlessDepositUtil.AmountLimit> getDepositAmountLimits(DepositEvent depositEvent, TransferDto depositTransfer) {
        AmountLimitResponse amountLimitResponse = null;
        String targetCurrency = depositTransfer.getTargetCurrency();
        try {
            amountLimitResponse = inrOrchestratorClient.getAmountLimits(targetCurrency).orElseThrow();
        } catch (Exception ex) {
            log.warn("Exception fetching live amount limits from inr-orchestrator for transfer={}, for currency = {}", depositTransfer.getId(),
                targetCurrency);
        }
        return BorderlessDepositUtil.getAmountConfiguration(amountLimitResponse, targetCurrency);
    }

    @Override
    public Optional<String> getRefundedDepositTransferTag(TransferDto depositTransfer, ReceiveOnlyDepositProcessor.ProcessingEventType processingEventType) {
        if (processingEventType.equals(ProcessingEventType.CANCEL_DEPOSIT)) {
            return Optional.of(RECEIVE_INR_TRANSFER_CANCEL);
        } else if (processingEventType.equals(ProcessingEventType.INVALID_DEPOSIT_AMOUNT)) {
            return Optional.of(RECEIVE_INR_INVALID_DEPOSIT_AMOUNT);
        } else if (processingEventType.equals(ProcessingEventType.BLACKLISTED_CURRENCY)) {
            return Optional.of(RECEIVE_INR_BLACKLISTED_CURRENCY);
        } else if (processingEventType == ProcessingEventType.UNSUPPORTED_DEPOSIT_FLOW) {
            return Optional.of(RECEIVE_INR_UNSUPPORTED_DEPOSIT_FLOW);
        }

        log.info("Invalid processing event type: {}. Skipping adding tag", processingEventType);
        return Optional.empty();
    }

    @Override
    public void postRefundTransfer(DepositEvent depositEvent, TransferDto depositTransfer, ProcessingEventType processingEventType) {
        if (ProcessingEventType.INVALID_DEPOSIT_AMOUNT.equals(processingEventType)) {
            sendInvalidAmountAutoCancellationNotification(depositEvent, depositTransfer);
        }
    }

    private boolean isEligibleForFirstTimeFeeCredit(Profile profile) {
        return !autoTransferRepository.existsAutoTransfersByProfileId(profile.getId()) &&
            features.isEnabledForProfile(FEE_CREDITS_FOR_FIRST_TRANSFER, profile.getId());
    }

    private static CreateFeeCreditDto createFeeCreditRequest(Profile profile) {
        return new CreateFeeCreditDto(
            profile.getUserId(),
            UUID.nameUUIDFromBytes((FEE_CREDIT_NAMESPACE_UUID + profile.getId()).getBytes()).toString(),
            new CreateFeeCreditDiscountCriteriaDto(FEE_CREDIT_FOR_SMALL_TRANSFER_IN_POUNDS, 0L),
            DiscountType.FEE_CREDIT.name(),
            profile.getId(),
            FEE_CREDIT_REASON,
            null,
            new AssignmentDetailsDto()
        );
    }

    private Optional<Account> getVerifiedBankAccountForProfile(Long profileId) {
        try {
            var verifiedAccountRecord = inrOrchestratorClient.getVerifiedAccountForProfile(profileId);
            if (verifiedAccountRecord.isEmpty() || !verifiedAccountRecord.get().isSuccessful()) {
                log.info("Got empty verified account from inr-orchestrator for profile {}", profileId);
                return Optional.empty();
            }

            var account = accountDetailsClient.getAccount(verifiedAccountRecord.get().getVerifiedAccountId());
            if (account == null) {
                log.info("Got empty response from ADS for verified account with id {}",
                    verifiedAccountRecord.get().getVerifiedAccountId());
                return Optional.empty();
            }

            return Optional.of(account);
        } catch (Exception ex) {
            log.error("Unable to fetch verified bank account for profile {}", profileId, ex);
            return Optional.empty();
        }
    }

    private boolean shouldOpenSelfService(PayoutInfoResponse payoutInfo) {
        // Sender country being FATF high risk error isn't fixable by customer, so we shouldn't open a self-service
        return Optional.ofNullable(payoutInfo).map(payoutInfoResponse ->
            !payoutInfoResponse.isSuccessful() && !SENDER_COUNTRY_HIGH_RISK_ERROR.equals(payoutInfoResponse.getMessage())
        ).orElse(true);
    }

    private boolean shouldOpenSelfServiceNew(PayoutInfoResponse payoutInfo) {
        // Sender country being FATF high risk error isn't fixable by customer, so we shouldn't open a self-service
        return Optional.ofNullable(payoutInfo).map(payoutInfoResponse ->
            (!payoutInfoResponse.isSuccessful() && !SENDER_COUNTRY_HIGH_RISK_ERROR.equals(payoutInfoResponse.getMessage())) ||
                (payoutInfoResponse.isSuccessful() && StringUtils.isBlank(payoutInfoResponse.getPaymentReference()))
        ).orElse(true);
    }

    private Optional<PayoutInfoResponse> fetchPayoutInfo(DepositEvent depositEvent) {
        var depositTransferId = ReceiveOnlyUtil.getTransferIdFromDepositEvent(depositEvent).orElseThrow(
            () -> new IllegalArgumentException("missing deposit transfer id in payload for profile = " + depositEvent.getProfileId())
        );
        // Hardcoding payout transfer id as we don't use the data affected by it
        return inrOrchestratorClient.getOpgspPayoutReportingInfoForTransfer(depositEvent.getProfileId(), 1L, depositTransferId);
    }

    private Account logAndCreateEmptyAccount(Profile profile) {
        String message = String.format(SLACK_MESSAGE, profile.getId(), profile.getId());
        notificationService.notify(Notification.builder()
            .username("auto-transfer")
            .channel("#receive-only-monitoring")
            .text(message)
            .build());
        return getOrCreateEmptyRecipient(profile, SiteCurrency.INR);
    }

    private void updateTransferPurpose(PublicTransferDto payoutTransfer, PayoutInfoResponse payoutInfo, Long profileId) {
        var transfer = VerifiableTransferDTO.builder()
            .transferId(payoutTransfer.getId())
            .profileId(profileId)
            .invoiceValue(payoutTransfer.getSourceValue().doubleValue())
            .targetValue(payoutTransfer.getTargetValue().doubleValue())
            .quoteId(payoutTransfer.getQuoteUuid())
            .sourceCurrencyCode(payoutTransfer.getSourceCurrency())
            .targetCurrencyCode(payoutTransfer.getTargetCurrency())
            .targetRecipientId(payoutTransfer.getTargetAccount())
            .build();
        var transferPurpose = new TransferPurposeDTO();
        transferPurpose.setCode(payoutInfo.getPurpose());
        transferPurpose.setRationale("RECEIVE_INR_BUSINESS");
        var saveTransferPurposeDto = SaveTransferPurposeCommand.builder()
            .transfer(transfer)
            .transferPurposes(List.of(transferPurpose))
            .build();

        try {
            verificationClient.updateTransferPurpose(saveTransferPurposeDto).block();
        } catch (Exception ex) {
            // Suppress the exception as it's part of data reconciliation process and not blocking
            log.info("Error occurred while persisting the transfer purpose: {} on transfer: {} for profile: {}. Exception={}",
                payoutInfo.getPurpose(), payoutTransfer.getId(), profileId, ex.getMessage(), ex);
        }
    }

    private void payForTransferUsingBalance(PublicTransferDto transfer, Long profileId) {
        var transferId = transfer.getId();
        var request = BalanceFundingRequest.builder()
            .transferId(transferId)
            .profileId(profileId)
            .payinSessionId(transfer.getPayinSessionId())
            .build();
        if (sessionBalanceFundingToggle.isEnabled(profileId)) {
            payinServiceClient.processBalancePayin(request);
            return;
        }
        var result = payinServiceClient.makePayment(request);
        log.info("Payment attempt result for transfer:{} is {} {}",
            transferId,
            result.map(PaymentAttemptResponse::getStatus).orElse(null),
            result.map(PaymentAttemptResponse::getErrorCode).orElse("")
        );
        Preconditions.checkArgument(
            result.filter(r -> r.getStatus() != ResponseStatus.REJECTED).isPresent(),
            "Pay-in rejected for transfer");
    }

    private boolean isReceiveInrPaymentReferenceCollectionEnabled(Long profileId) {
        return features.isEnabledForProfile(RECEIVE_INR_PAYMENT_REFERENCE_COLLECTION, profileId);
    }

    private void sendInvalidAmountAutoCancellationNotification(DepositEvent depositEvent, TransferDto depositTransfer) {
        if (BorderlessDepositUtil.isAllowedForMicroDeposit(depositTransfer.getTargetCurrency(), depositTransfer.getTargetValue())) {
            // Don't send notifications for micro-deposits
            return;
        }
        AmountLimitResponse amountLimitResponseOptional = null;
        try {
            amountLimitResponseOptional = inrOrchestratorClient.getAmountLimits(depositTransfer.getSourceCurrency()).orElseThrow();
        } catch (Exception ex) {
            log.warn("Exception fetching live amount limits from inr-orchestrator for transfer={}", depositTransfer.getId());
        }
        var amountLimitConfiguration = BorderlessDepositUtil.getAmountConfiguration(amountLimitResponseOptional, depositTransfer.getTargetCurrency());
        if (amountLimitConfiguration.isEmpty()) {
            log.warn("No configuration exists for deposit transfer currency: {}. Marking task as done", depositTransfer.getTargetCurrency());
            return;
        }

        var amountLimitType = MINIMUM_AMOUNT_LIMIT_TYPE;
        var amountLimit = AmountInformationPayload.builder().amount(BigDecimal.valueOf(amountLimitConfiguration.get().getMinAmountLimit()))
            .currency(depositTransfer.getTargetCurrency()).build();
        if (depositTransfer.getTargetValue() > amountLimitConfiguration.get().getMaxAmountLimit()) {
            amountLimitType = MAXIMUM_AMOUNT_LIMIT_TYPE;
            amountLimit.setAmount(BigDecimal.valueOf(amountLimitConfiguration.get().getMaxAmountLimit()));
        }

        receiveOnlyNotificationHandler.sendInvalidAmountCancellationNotification(depositEvent, depositTransfer, amountLimitType, amountLimit);
    }

    @Data
    public static class MissingPaymentRequestPayloadDto {

        @JsonProperty("depositId")
        private final String channelReferenceId;
    }
}
