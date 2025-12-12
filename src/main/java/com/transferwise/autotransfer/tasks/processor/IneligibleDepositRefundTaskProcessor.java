package com.transferwise.autotransfer.tasks.processor;

import static com.transferwise.autotransfer.util.BorderlessDepositUtil.getTransferIdFromDepositEvent;

import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.ineligibledeposit.IIneligibleDepositChecker;
import com.transferwise.autotransfer.infrastructure.service.RefundTransferService;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.LogUtil;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.domain.Country;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor.ProcessResult.ResultCode;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class IneligibleDepositRefundTaskProcessor implements ISyncTaskProcessor {

    private final TransferClient transferClient;
    @Qualifier("cached")
    private final ProfileClient profileClient;
    private final MeterRegistry meterRegistry;
    private final List<IIneligibleDepositChecker> ineligibleDepositCheckers;
    private final RefundTransferService refundTransferService;
    private static final Map<Country, String> cancelTagByCountry = Map.of(Country.IN, "personal-ind-profile-unsupported-deposit-flow");
    private static final JsonConverter jsonConverter = DefaultJsonConverter.instance();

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
                () -> processInternal(depositEvent, task.getId()));

            success = true;
            return result;
        } finally {
            meterRegistry.counter("process_ineligible_deposit", "success", String.valueOf(success)).increment();
        }
    }

    private ProcessResult processInternal(DepositEvent depositEvent, UUID idempotenceId) {
        var profile = profileClient.getProfileById(depositEvent.getProfileId());
        if (profile == null) {
            log.warn("No profile found for profileId={}", depositEvent.getProfileId());
            return new ProcessResult().setResultCode(ResultCode.DONE);
        }
        var depositChecker = ineligibleDepositCheckers.stream().filter(checker -> checker.handles(profile)).findFirst();
        if (depositChecker.isEmpty()) {
            log.warn("No ineligibility checker for profileId={}", depositEvent.getProfileId());
            return new ProcessResult().setResultCode(ResultCode.DONE);
        }
        var depositTransferId = getTransferIdFromDepositEvent(depositEvent);
        var depositTransferOptional = depositTransferId.flatMap(transferClient::findById);
        if (depositTransferOptional.isEmpty()) {
            log.error("[INELIGIBLE DEPOSIT AUTO REFUND] Unable to find deposit transfer to refund for deposit={} for profile={}",
                depositEvent.getStepId(), depositEvent.getProfileId());
            return new ProcessResult().setResultCode(ResultCode.COMMIT_AND_RETRY);
        }

        var depositTransfer = depositTransferOptional.get();
        boolean isIneligibleDepositTransfer = depositChecker.map(checker -> checker.isIneligibleDepositTransfer(depositEvent, depositTransfer))
            .orElse(false);
        if (!isIneligibleDepositTransfer) {
            log.info("[INELIGIBLE DEPOSIT AUTO REFUND] deposit transfer with transferId={} is eligible. Not refunding", depositTransferId);
            return new ProcessResult().setResultCode(ResultCode.DONE);
        }
        var profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code()).orElseThrow(
            () -> new IllegalStateException("Profile country is not found for profileId=" + depositEvent.getProfileId())
        );
        var tagName = cancelTagByCountry.get(profileCountry);
        if (tagName != null) {
            refundTransferService.addTransferTag(depositTransfer.getId(), tagName);
        }
        refundTransferService.refundDepositTransfer(depositEvent, depositTransfer, idempotenceId);
        return new ProcessResult().setResultCode(ResultCode.DONE);
    }

}
