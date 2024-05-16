package com.transferwise.autotransfer.receiveonly.tasks;

import static com.transferwise.autotransfer.receiveonly.tasks.Constants.TRANSFER_CANCELLED_STATES;
import static com.transferwise.autotransfer.util.BorderlessDepositUtil.getTransferIdFromDepositEvent;
import static com.transferwise.autotransfer.util.Features.*;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.FeatureServiceClient;
import com.transferwise.autotransfer.client.payin.PayinClientException;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.persistence.repository.AutoTransferRepository;
import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.autotransfer.service.messaging.notification.Notification;
import com.transferwise.autotransfer.service.messaging.notification.NotificationService;
import com.transferwise.autotransfer.util.BorderlessDepositUtil;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.LogUtil;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.inrorchestrator.client.InrOrchestratorClient;
import com.transferwise.inrorchestrator.interfaces.response.AmountLimitResponse;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.transfer.api.entity.TransferAttributeDto;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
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
    private final InrOrchestratorClient inrOrchestratorClient;

    @Override
    public ProcessResult process(ITask task) {
        var success = false;
        try {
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
            if(!isReceiveInrPaymentReferenceCollectionEnabled(profileId)) {
                receiveOnlyComplianceCheckService.addReceiveOnlyComplianceCheckTask(profileId, ReceiveOnlyComplianceCheckTrigger.BALANCE_DEPOSIT.name(),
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

        if (BLACKLISTED_SOURCE_CCY_LIST.contains(depositTransfer.getSourceCurrency())
            || BLACKLISTED_SOURCE_CCY_LIST.contains(depositTransfer.getTargetCurrency())) {
            log.info("Blacklisted deposit currency: {} to {} used for receive INR transfer",
                depositTransfer.getSourceCurrency(), depositTransfer.getTargetCurrency());
            refundBackToSender.execute(depositEvent, idempotenceId, ReceiveOnlyDepositProcessor.ProcessingEventType.BLACKLISTED_CURRENCY);
            return;
        }

        var amountLimitConfiguration = getAmountLimits(depositTransfer);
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

    // NOTE: Fetching target currency limits since the DepositAmount checks are run against the targetValue.
    private Optional<BorderlessDepositUtil.AmountLimit> getAmountLimits(TransferDto depositTransfer) {
        AmountLimitResponse amountLimitResponse = null;
        String targetCurrency = depositTransfer.getTargetCurrency();
        try {
            amountLimitResponse = inrOrchestratorClient.getAmountLimits(targetCurrency).block();
        } catch (Exception ex) {
            log.warn("Exception fetching live amount limits from inr-orchestrator for transfer={}, for currency = {}", depositTransfer.getId(),
                targetCurrency);
        }
        return BorderlessDepositUtil.getAmountConfiguration(amountLimitResponse, targetCurrency);
    }
}
