package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class StartHoldLimitRemediationDelayedTaskProcessor implements ISyncTaskProcessor {

    private final ITasksService tasksService;

    private final GetExcessMoney getExcessMoney;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    private static final ZoneId SINGAPORE_ZONE = ZoneId.of("Asia/Singapore");
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    @Override
    public ProcessResult process(ITask task) {
        try {
            StartHoldLimitRemediationCommand command = jsonConverter.toObject(task.getData(), StartHoldLimitRemediationCommand.class);
            log.info("[StartHoldLimitRemediationDelayedTaskProcessor] processing StartHoldLimitRemediationCommand: {}", command.profileId());
            Optional<ExcessMoney> excessMoney = getExcessMoney.execute(command.profileId());

            if (excessMoney.isEmpty()) {
                log.info("No excess money entity found for profile: {}. Skip remediation steps", command.profileId());
                return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
            }

            final var runAfterTime = ExcessMoneyUtil.getNextEndOfDayRunTime(SINGAPORE_ZONE);
            final var taskId = generateTaskIdForStartRemediationTask(command.profileId(), runAfterTime.toLocalDate());
            var commandToEnqueue = new StartHoldLimitRemediationCommand(
                command.profileId(),
                excessMoney.get().getExcessAmount().getValue(),
                excessMoney.get().getExcessAmount().getCurrency(),
                command.transferId(),
                command.depositEventBalanceId(),
                command.depositEventGroupId(),
                taskId.toString() // ensures that reservation id is unique for EOD for ccy
            );

            tasksService.addTask(new ITasksService
                .AddTaskRequest()
                .setTaskId(taskId)
                .setData(jsonConverter.fromObjectToBytes(commandToEnqueue))
                .setType(TaskType.START_HOLD_LIMIT_REMEDIATION.name())
                .setRunAfterTime(runAfterTime));
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }

    // Ensures that there is one remediation task per scheduled day for a profile
    private UUID generateTaskIdForStartRemediationTask(Long profileId, LocalDate reservationDate) {
        final String date = reservationDate.format(DATE_FORMATTER);
        return UUID.nameUUIDFromBytes(("sg-remediation-" + profileId + "-" + date).getBytes(StandardCharsets.UTF_8));
    }

}
