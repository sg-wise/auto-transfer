package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.model.Permissions;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.balance.api.event.v2.DepositEvent;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.ITasksService;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(path = {"/v1/debug"})
@AllArgsConstructor
public class DebugController {

	private final ITasksService tasksService;
	private final JsonConverter jsonConverter;

	// temporary endpoint added to retrigger processing a deposit event
	@Secured({Permissions.ROLE_SOUTH_ASIA_DEV})
	@PostMapping(path = "/auto-transfer-receive-only-deposit-event", consumes = "application/json")
	public ResponseEntity autoTransferReceiveOnlyDepositEvent(@RequestBody DepositEvent depositEvent) {
		var task =
				tasksService.addTask(
						new ITasksService.AddTaskRequest()
								.setTaskId(UUID.randomUUID())
								.setType(TaskType.RECEIVE_ONLY_DEPOSIT.name())
								.setData(jsonConverter.fromObjectToBytes(depositEvent))
                );
		return ResponseEntity.ok(task.getTaskId());
	}
}
