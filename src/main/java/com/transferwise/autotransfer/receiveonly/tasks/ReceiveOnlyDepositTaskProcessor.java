package com.transferwise.autotransfer.receiveonly.tasks;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.TRANSFER_CANCELLED_STATES;
import static com.transferwise.autotransfer.util.BorderlessDepositUtil.getTransferIdFromDepositEvent;
import static com.transferwise.autotransfer.util.Features.*;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.account.interfaces.v2.AccountDetailsType;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.payin.PayinClientException;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.client.verification.InternalVerificationClient;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.tasks.TaskConfigurationHelper;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.LogUtil;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import com.transferwise.verification.evidence.client.api.EvidenceState;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;


@Slf4j
@Component
@RequiredArgsConstructor
public class ReceiveOnlyDepositTaskProcessor implements ISyncTaskProcessor {

    public static final String FEE_CREDITS_FOR_FIRST_TRANSFER = "fee-credits-for-first-rinr-transfer";
    private static final String SKIP_AUTO_TRANSFER_FOR_PROFILE = "SKIP_AUTO_TRANSFER_FOR_PROFILE";
    private static final String PAYOUT_PROCESS_FAILURE_SLACK_MESSAGE = "Failed to process r.INR payout for profileId=<https://ninjas.transferwise.com/verify/profileVerify/%d|%d>, error=%s";
    private static final Set<String> BLACKLISTED_SOURCE_CCY_LIST = Set.of(SiteCurrency.PKR.name(), SiteCurrency.INR.name());

    private static final TransferAttributeDto INITIATION_FLOW_FEATURE_CHARGE = TransferAttributeDto.builder()
        .type(TransferAttributeType.INITIATION_FLOW.name())
        .value(TransferAttributeValue.FEATURE_CHARGE.name())
        .build();

    @Qualifier("cached")
    private final BalanceClient balanceClient;
    @Qualifier("receiveOnlyDepositAutoTransferProcessor")
    private final ReceiveOnlyDepositProcessor payoutToLocalAccount;
    @Qualifier("receiveOnlyDepositRefundProcessor")
    private final ReceiveOnlyDepositProcessor refundBackToSender;
    private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;
    private final TransferClient transferClient;
    private static final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final MeterRegistry meterRegistry;
    private final AutoTransferRepository autoTransferRepository;
    private final ProcessResult DONE = new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
    private final FeatureServiceClient featureServiceClient;
    private final NotificationService notificationService;
    private final ReceiveOnlyProfileHandlerProvider receiveOnlyProfileHandlerProvider;
    private final AccountDetailsClient accountDetailsClient;
    private final InternalVerificationClient verificationClient;
    private final ISystemOptionService systemOptionService;
    private final TaskConfigurationHelper taskConfigurationHelper;

    @Override
    public ProcessResult process(ITask task) {
        var success = false;
        try {
            // Temporary logic to migrate to wkp
            if (taskConfigurationHelper.shouldSkipTaskProcessingForWkpMigration(task)) {
                // There is no producer with task data as DepositEvent in the codebase
                jsonConverter.toObject(task.getData(), DepositEvent.class);
                log.info("Successfully processed receive only deposit event with {}. Skip processing and mark task as done", task.getSubType());
                return DONE;
            }

            var depositEvent = jsonConverter.toObject(task.getData(), DepositEvent.class);
            var result = LogUtil.wrap(
                "depositStepId", depositEvent.getStepId().toString(),
                "profileId", depositEvent.getProfileId().toString(),
                "depositChannelName", depositEvent.getChannel().getName(),
                "depositChannelReference", depositEvent.getChannel().getReferenceId(),
                () -> processInternal(depositEvent, task));

            success = true;
            return result;
        } finally {
            meterRegistry.counter("process_receive_only_deposit", "success", String.valueOf(success)).increment();
        }
    }

    public ProcessResult processInternal(DepositEvent depositEvent, ITask task) {
        var profileId = depositEvent.getProfileId();
        if (!balanceClient.isProfileReceiveOnlyEligible(profileId)) {
            log.info("Skip processing of deposit event as profile is not RECEIVE_ONLY for profile {}", profileId);
            return DONE;
        }

        if (featureServiceClient.isEnabledForProfile(SKIP_AUTO_TRANSFER_FOR_PROFILE, profileId)) {
            log.info("Skip processing of deposit event as profile {} is assigned to feature {}", profileId, SKIP_AUTO_TRANSFER_FOR_PROFILE);
            return DONE;
        }

        var depositTransfer = getTransferIdFromDepositEvent(depositEvent).flatMap(transferClient::findById)
            .orElseThrow(() -> new IllegalStateException("Unable to retrieve transfer"));

        if (BorderlessDepositUtil.isAllowedForMicroDeposit(depositTransfer.getTargetCurrency(), depositTransfer.getTargetValue())) {
            log.info("Amount eligible as a micro-deposit. Skipping auto-transfer processing for profile: {}", depositEvent.getProfileId());
            receiveOnlyComplianceCheckService.addReceiveOnlyMicroDepositComplianceCheckTask(depositEvent,
                ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(), task.getId());
            return DONE;
        }

        if (isInrFeatureChargeTransfer(depositTransfer)) {
            log.info("Skip processing of deposit event as it seems to be meant for paying for feature charge. profile: {}, amount: {}, currency: {}",
                profileId, depositTransfer.getSourceValue(), depositTransfer.getSourceCurrency());
            return DONE;
        }

        try {
            processDepositEvent(depositEvent, depositTransfer, task.getId());
        } catch (PayinClientException e) {
            // send this notification once, as task will automatically retry until max attempts are reached
            if (task.getProcessingTriesCount() == 1) {
                sendPayinFailedNotification(e, profileId);
            }
            throw e;
        } finally {
            // this code block will be removed after rollout
            if (!isReceiveInrPaymentReferenceCollectionEnabled(profileId)) {
                receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(profileId,
                    ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(),
                    task.getId(), ReceiveOnlyComplianceCheckService.SCHEDULED_TASK_RUN_AFTER);
            }
        }

        return DONE;
    }

    private boolean isInrFeatureChargeTransfer(TransferDto depositTransfer) {
        return SiteCurrency.INR.name().equals(depositTransfer.getSourceCurrency()) &&
            SiteCurrency.INR.name().equals(depositTransfer.getTargetCurrency()) &&
            BorderlessDepositUtil.transferContainsAttribute(depositTransfer, INITIATION_FLOW_FEATURE_CHARGE);
    }

    private void sendPayinFailedNotification(PayinClientException e, Long profileId) {
        var message = String.format(PAYOUT_PROCESS_FAILURE_SLACK_MESSAGE, profileId, profileId, e.getMessage());
        notificationService.notify(Notification.builder()
            .username("auto-transfer")
            .channel("#receive-only-monitoring")
            .text(message)
            .build());
    }

    private void processDepositEvent(DepositEvent depositEvent, TransferDto depositTransfer, UUID idempotenceId) {
        if (isDepositDueToAutoTransferCancellation(depositTransfer)) {
            refundBackToSender.execute(depositEvent, idempotenceId, ReceiveOnlyDepositProcessor.ProcessingEventType.CANCEL_DEPOSIT);
            return;
        }

        if (systemOptionService.getBooleanValue(SystemOptions.ENABLE_RECEIVE_ONLY_M2E_REFUND_CHECK, false)
            && isDepositDueToM2EFlow(depositTransfer)
            && !isBusinessVerified(depositEvent.getProfileId())) {
            refundBackToSender.execute(depositEvent, idempotenceId, ReceiveOnlyDepositProcessor.ProcessingEventType.UNSUPPORTED_DEPOSIT_FLOW);
            return;
        }

        if (BLACKLISTED_SOURCE_CCY_LIST.contains(depositTransfer.getSourceCurrency())
            || BLACKLISTED_SOURCE_CCY_LIST.contains(depositTransfer.getTargetCurrency())) {
            log.info("Blacklisted deposit currency: {} to {} used for receive INR transfer",
                depositTransfer.getSourceCurrency(), depositTransfer.getTargetCurrency());
            refundBackToSender.execute(depositEvent, idempotenceId, ReceiveOnlyDepositProcessor.ProcessingEventType.BLACKLISTED_CURRENCY);
            return;
        }

        var profileHandler = receiveOnlyProfileHandlerProvider.getApplicableProfileHandler(depositEvent.getProfileId());

        var amountLimitConfiguration = profileHandler.getDepositAmountLimits(depositEvent, depositTransfer);
        if (amountLimitConfiguration.isEmpty()) {
            log.warn("No configuration exists for deposit transfer currency: {}. Marking task as done", depositTransfer.getTargetCurrency());
            return;
        }

        if (!isDepositAmountAllowed(depositTransfer, depositEvent.getProfileId(), amountLimitConfiguration.get())) {
            log.info("Amount: {} {} is not within the allowed limit for profile: {}. Processing refund of pay-in",
                depositTransfer.getTargetCurrency(), depositTransfer.getTargetValue(), depositEvent.getProfileId());
            refundBackToSender.execute(depositEvent, idempotenceId, ReceiveOnlyDepositProcessor.ProcessingEventType.INVALID_DEPOSIT_AMOUNT);
            receiveOnlyComplianceCheckService.notifyForInvalidAmount(depositEvent);
            return;
        }

        payoutToLocalAccount.execute(depositEvent, idempotenceId, ReceiveOnlyDepositProcessor.ProcessingEventType.DEPOSIT);
    }

    @Override
    public boolean isTransactional(ITask task) {
        return false;
    }

    private boolean isDepositDueToAutoTransferCancellation(TransferDto depositTransfer) {
        return TRANSFER_CANCELLED_STATES.contains(depositTransfer.getState());
    }

    private boolean isDepositDueToM2EFlow(TransferDto depositTransfer) {
        if (depositTransfer.getOriginalRecipient() != null) {
            try {
                var account = accountDetailsClient.getAccount(depositTransfer.getOriginalRecipient());

                return Optional.ofNullable(account)
                    .map(Account::getType)
                    .map(type -> AccountDetailsType.Email.name().equals(type))
                    .orElse(false);
            } catch (Exception e) {
                log.warn("Unable to determine isDepositDueToM2EFlow for originalRecipient={}", depositTransfer.getOriginalRecipient(), e);
                return false; // return false by default to not affect main flow in case of ADS outage
            }
        }

        return false;
    }

    private boolean isBusinessVerified(Long profileId) {
        try {
            var credentialState = verificationClient.getCredentialState(profileId, PieceOfEvidenceType.BUSINESS.getApiName()).blockOptional();

            return credentialState.isPresent() && EvidenceState.VERIFIED.name().equals(credentialState.get().getState());
        } catch (Exception e) {
            log.warn("Unable to determine isBusinessVerified for profileId={}", profileId, e);
            return true; // return true by default to not affect main flow in case of ADS outage
        }
    }

    private boolean isDepositAmountAllowed(TransferDto depositTransfer, Long targetProfileId, BorderlessDepositUtil.AmountLimit amountLimit) {
        if (eligibleForFirstTimeFeeCredit(depositTransfer, amountLimit, targetProfileId)) {
            return true;
        }
        return depositTransfer.getTargetValue() <= amountLimit.getMaxAmountLimit() &&
            depositTransfer.getTargetValue() >= amountLimit.getMinAmountLimit();
    }

    private boolean eligibleForFirstTimeFeeCredit(TransferDto depositTransfer, BorderlessDepositUtil.AmountLimit amountLimit, Long profileId) {
        return !autoTransferRepository.existsAutoTransfersByProfileId(profileId)
            && depositTransfer.getTargetValue() <= amountLimit.getMinAmountLimit()
            && featureServiceClient.assignForProfile(FEE_CREDITS_FOR_FIRST_TRANSFER, profileId);
    }

    private boolean isReceiveInrPaymentReferenceCollectionEnabled(Long profileId) {
        return featureServiceClient.isEnabledForProfile(RECEIVE_INR_PAYMENT_REFERENCE_COLLECTION, profileId);
    }
}
