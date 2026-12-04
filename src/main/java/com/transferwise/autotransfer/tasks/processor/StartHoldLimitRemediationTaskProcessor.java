package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.StartHoldLimitRemediation;
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.domain.Country;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StartHoldLimitRemediationTaskProcessor implements ISyncTaskProcessor {

    private final StartHoldLimitRemediation startHoldLimitRemediation;
    private final ProfileService profileService;
    private final ISystemOptionService systemOptionService;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            log.info("[StartHoldLimitRemediationTaskProcessor] processing StartHoldLimitRemediationCommand");
            StartHoldLimitRemediationCommand command = jsonConverter.toObject(task.getData(), StartHoldLimitRemediationCommand.class);
            if (!systemOptionService.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true)
                && Country.SG.countryISO3code().equalsIgnoreCase(profileService.getProfileById(command.profileId()).getAddress().getCountryIso3Code())) {
                log.info("Singapore hold-limit remediation is disabled; skipping task for profile {}", command.profileId());
                return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
            }
            startHoldLimitRemediation.execute(command);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }

}
