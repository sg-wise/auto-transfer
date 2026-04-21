package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.HoldLimitBreachRecordService;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ProcessInvestmentStateChangeForHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.HoldLimitReservationReleaseCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.autotransfer.util.ExcessMoneyUtil;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.domain.Country;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.ITask;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor;
import com.wise.balance.interfaces.query.BalancesQuery;
import com.wise.balance.interfaces.vo.BalanceTypeValue;
import com.wise.balance.interfaces.vo.v4.BalanceValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.transferwise.balance.investments.api.vo.InvestedBalanceStateValue.INVESTED;
import static com.transferwise.balance.investments.api.vo.InvestedBalanceStateValue.NOT_INVESTED;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor implements ISyncTaskProcessor {

    private static final String INVESTMENT_STATE_CHANGE_EVENT_HOLD_REMEDIATION_CHECK = "investment_state_change_event_hold_remediation_check";

    @Qualifier("cached")
    private final ProfileClient profileClient;
    @Qualifier("cached")
    private final BalanceClient balanceClient;
    private final Features features;
    private final GetExcessMoney getExcessMoney;
    private final HoldLimitBreachRecordService holdLimitBreachRecordService;
    private final ITasksService tasksService;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] processing ProcessInvestmentStateChangeForHoldLimitRemediationCommand");
            ProcessInvestmentStateChangeForHoldLimitRemediationCommand command = jsonConverter.toObject(task.getData(), ProcessInvestmentStateChangeForHoldLimitRemediationCommand.class);

            if (NOT_INVESTED.name().equalsIgnoreCase(command.newState()) && shouldStartHoldLimitRemediation(command)) {
                createStartHoldLimitRemediationTask(command);
            } else if (INVESTED.name().equalsIgnoreCase(command.newState()) && shouldStartHoldLimitReservationRelease(command)) {
                createReservationReleaseTask(command);
            } else {
                log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Conditions not met for starting hold limit remediation for profile {}", command.profileId());
            }

            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.DONE);
        } catch (Exception ex) {
            log.error("Error occurred while processing ProcessInvestmentStateChangeForHoldLimitRemediationCommand. Will commit and retry. Exception: {}", ex.getMessage(), ex);
            return new ISyncTaskProcessor.ProcessResult().setResultCode(ProcessResult.ResultCode.COMMIT_AND_RETRY);
        }
    }

    private boolean shouldStartHoldLimitRemediation(ProcessInvestmentStateChangeForHoldLimitRemediationCommand command) {
        boolean isProfileWithExcessMoney = getExcessMoney.exists(command.profileId());
        if (!isProfileWithExcessMoney) {
            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Profile {} does not have excess money",
                command.profileId());
            return false;
        }

        boolean featureAssignment = features.assignForProfile(
            INVESTMENT_STATE_CHANGE_EVENT_HOLD_REMEDIATION_CHECK, command.profileId());
        if (!featureAssignment) {
            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Feature is not assigned for profile {}",
                command.profileId());
            return false;
        }

        return true;
    }

    private boolean shouldStartHoldLimitReservationRelease(ProcessInvestmentStateChangeForHoldLimitRemediationCommand command) {
        var profile = profileClient.getProfileById(command.profileId());
        if (!Country.SG.countryISO3code().equalsIgnoreCase(profile.getAddress().getCountryIso3Code())) {
            return false;
        }
        var balance = balanceClient.getBalance(command.profileId(), command.balanceId())
            .orElseThrow(() -> new IllegalArgumentException("balance not found: " + command.balanceId()));
        if (BalanceTypeValue.SAVINGS.name().equals(balance.getType())) {
            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Ignoring investment state change for JAR balance for profile {} and balance {} as whole balance needs to be invested",
                command.profileId(), command.balanceId());
            return false;
        }
        boolean isProfileWithExcessMoney = getExcessMoney.exists(command.profileId());
        if (isProfileWithExcessMoney) {
            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Profile {} has excess money", command.profileId());
            return false;
        }

        return !holdLimitBreachRecordService.getAllOpenHoldLimitBreachForProfileId(command.profileId()).isEmpty();
    }

    private void createStartHoldLimitRemediationTask(ProcessInvestmentStateChangeForHoldLimitRemediationCommand command) {
        Optional<StartHoldLimitRemediationCommand> startCommand = createStartHoldLimitRemediationCommand(command);
        var profile = profileClient.getProfileById(command.profileId());
        if (startCommand.isPresent()) {
            tasksService.addTask(new ITasksService.AddTaskRequest()
                .setType(ExcessMoneyUtil.getRemediationTaskType(profile))
                .setTaskId(UUID.randomUUID())
                .setData(jsonConverter.fromObjectToBytes(startCommand.get()))
            );

            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Created START_HOLD_LIMIT_REMEDIATION task for profile {}",
                command.profileId());
        }
    }

    private void createReservationReleaseTask(ProcessInvestmentStateChangeForHoldLimitRemediationCommand command) {
        tasksService.addTask(new ITasksService.AddTaskRequest()
            .setType(TaskType.HOLD_LIMIT_RESERVATION_RELEASE.name())
            .setTaskId(UUID.randomUUID())
            .setData(jsonConverter.fromObjectToBytes(new HoldLimitReservationReleaseCommand(command.profileId(), HoldLimitReservationReleaseCommand.ReleaseReason.BELOW_HOLD_LIMIT)))
        );
        log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Created HOLD_LIMIT_RESERVATION_RELEASE task for profile {}",
            command.profileId());
    }

    private Optional<StartHoldLimitRemediationCommand> createStartHoldLimitRemediationCommand(ProcessInvestmentStateChangeForHoldLimitRemediationCommand command) {
        BalanceValue eventBalance = balanceClient.getProfileBalances(
            command.profileId(),
            BalancesQuery.builder()
                .types(List.of(BalanceTypeValue.STANDARD, BalanceTypeValue.SAVINGS))
                .build()
            )
            .stream()
            .filter(it -> it.getId().equals(command.balanceId()))
            .findFirst()
            .orElseThrow(() -> new RuntimeException("Balance not found for profile " + command.profileId() + " and balance id " + command.balanceId()));

        Optional<ExcessMoney> excessMoney = getExcessMoney.execute(command.profileId(), eventBalance.getCurrency());

        if (excessMoney.isEmpty()) {
            log.warn("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] No excess money found for profile {} with balance currency {}",
                command.profileId(), eventBalance.getCurrency());
            return Optional.empty();
        }

        String reservationIdempotencyId = "investment-state-change-" + command.profileId() + "-" + command.balanceId() + "-" + command.changedAt().toEpochMilli();

        log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Creating StartHoldLimitRemediationCommand for profile {} with excess amount {}",
            command.profileId(), excessMoney.get().getExcessAmount());

        return Optional.of(new StartHoldLimitRemediationCommand(
            command.profileId(),
            excessMoney.get().getExcessAmount().getValue(),
            excessMoney.get().getExcessAmount().getCurrency(),
            null,
            null,
            null,
            reservationIdempotencyId
        ));
    }
}
