package com.transferwise.autotransfer.api.grouplimit;

import com.transferwise.autotransfer.config.security.policy.backoffice.SouthEastAsiaDevPolicy;
import com.transferwise.autotransfer.config.security.policy.service.MmRuleExecutorPolicy;
import com.transferwise.autotransfer.infrastructure.service.grouplimit.GetGroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoneyHeldGroupLimit;
import com.transferwise.autotransfer.model.grouplimit.MoveGroupExcessFundCommand;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.wise.common.security.annotations.AllOf;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping(path = {"/v1/profiles/{profileId}/group-limit"})
@Slf4j
@AllArgsConstructor
@SecurityPolicy(anyOf = {
    @AllOf(MmRuleExecutorPolicy.class),
    @AllOf(SouthEastAsiaDevPolicy.class)
})
public class GroupLimitController {

    private final GetGroupLimit getGroupLimit;
    private final ITasksService tasksService;
    private final ITaskDataSerializer taskDataSerializer;

    @GetMapping("/{balanceId}")
    public ResponseEntity<MoneyHeldGroupLimitDto> getGroupLimit(
            @PathVariable Long profileId,
            @PathVariable Long balanceId) {

        log.info("Getting group limit for profileId: {} and balanceId: {}", profileId, balanceId);

        Optional<MoneyHeldGroupLimit> maybeGroupLimit = getGroupLimit.execute(profileId, balanceId);

        if (maybeGroupLimit.isEmpty()) {
            log.warn("No group limit found for profileId: {} and balanceId: {}", profileId, balanceId);
            return ResponseEntity.noContent().build();
        }

        MoneyHeldGroupLimit groupLimit = maybeGroupLimit.get();
        MoneyHeldGroupLimitDto dto = new MoneyHeldGroupLimitDto(
                groupLimit.groupLimit().groupType(),
                groupLimit.groupLimit().currency().getAlpha3Code(),
                groupLimit.groupLimit().amount(),
                groupLimit.moneyHeldInLimitCurrency()
        );

        return ResponseEntity.ok(dto);
    }

    @PostMapping("/move-excess-funds")
    public ResponseEntity<UUID> scheduleMoveGroupExcessFunds(
            @PathVariable Long profileId,
            @RequestParam Long balanceId,
            @RequestParam(required = false) Long groupId) {

        log.info("Scheduling MOVE_GROUP_EXCESS_FUND task for profileId: {}, balanceId: {}, groupId: {}",
                profileId, balanceId, groupId);

        MoveGroupExcessFundCommand command = new MoveGroupExcessFundCommand(profileId, balanceId, groupId);
        UUID taskId = UUID.randomUUID();

        ITasksService.AddTaskRequest request = new ITasksService.AddTaskRequest()
                .setTaskId(taskId)
                .setType(TaskType.MOVE_GROUP_EXCESS_FUND.name())
                .setData(taskDataSerializer.serializeToJson(command));

        tasksService.addTask(request);

        log.info("Successfully scheduled MOVE_GROUP_EXCESS_FUND task with taskId: {} for profileId: {}",
                taskId, profileId);

        return ResponseEntity.ok(taskId);
    }
}
