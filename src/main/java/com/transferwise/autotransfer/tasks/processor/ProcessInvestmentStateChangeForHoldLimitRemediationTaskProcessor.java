package com.transferwise.autotransfer.tasks.processor;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.feature.Features;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.infrastructure.service.excessmoney.GetExcessMoney;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.ProcessInvestmentStateChangeForHoldLimitRemediationCommand;
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.common.domain.Country;
import com.transferwise.profile.interfaces.Profile;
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

@Slf4j
@Component
@RequiredArgsConstructor
public class ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor implements ISyncTaskProcessor {

    private static final String INVESTMENT_STATE_CHANGE_EVENT_HOLD_REMEDIATION_CHECK = "investment_state_change_event_hold_remediation_check";
    private static final List<Country> DIVESTMENT_HOLD_LIMIT_SUPPORTING_COUNTRY = List.of(Country.MY);

    @Qualifier("cached")
    private final ProfileClient profileClient;
    @Qualifier("cached")
    private final BalanceClient balanceClient;
    private final Features features;
    private final GetExcessMoney getExcessMoney;
    private final ITasksService tasksService;

    private final JsonConverter jsonConverter = DefaultJsonConverter.instance();

    @Override
    public ProcessResult process(ITask iTask) {
        Task task = (Task) iTask;
        try {
            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] processing ProcessInvestmentStateChangeForHoldLimitRemediationCommand");
            ProcessInvestmentStateChangeForHoldLimitRemediationCommand command = jsonConverter.toObject(task.getData(), ProcessInvestmentStateChangeForHoldLimitRemediationCommand.class);

            if (shouldStartHoldLimitRemediation(command)) {
                createStartHoldLimitRemediationTask(command);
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
        Profile profile = profileClient.getProfileById(command.profileId());
        Optional<Country> profileCountry = Country.findByIso3Code(profile.getAddress().getCountryIso3Code());
        if (profileCountry.isEmpty() || !DIVESTMENT_HOLD_LIMIT_SUPPORTING_COUNTRY.contains(profileCountry.get())) {
            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Profile {} country {} is not supported",
                command.profileId(), profileCountry);
            return false;
        }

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

    private void createStartHoldLimitRemediationTask(ProcessInvestmentStateChangeForHoldLimitRemediationCommand command) {
        Optional<StartHoldLimitRemediationCommand> startCommand = createStartHoldLimitRemediationCommand(command);
        if (startCommand.isPresent()) {
            tasksService.addTask(new ITasksService.AddTaskRequest()
                .setType(TaskType.START_HOLD_LIMIT_REMEDIATION.name())
                .setTaskId(UUID.randomUUID())
                .setData(jsonConverter.fromObjectToBytes(startCommand.get()))
            );

            log.info("[ProcessInvestmentStateChangeForHoldLimitRemediationTaskProcessor] Created START_HOLD_LIMIT_REMEDIATION task for profile {}",
                command.profileId());
        }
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
            reservationIdempotencyId,
            true
        ));
    }
}
