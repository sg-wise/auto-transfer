package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.model.Permissions;
import com.transferwise.autotransfer.receiveonly.tasks.IndiaReceiveOnlyProfileHandler;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.common.mapper.JsonConverter;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping(path = {"/v1/debug"})
@AllArgsConstructor
public class DebugController {

	private final ITasksService tasksService;
	private final JsonConverter jsonConverter;
    private final SelfServiceClient selfServiceClient;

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

    @Secured({Permissions.ROLE_SOUTH_ASIA_DEV})
    @PostMapping(path = "/open-missing-payment-request", consumes = "application/json")
    public ResponseEntity<String> openMissingPaymentRequestSelfService(@RequestParam Long payoutTransferId, @RequestParam String depositChannelReference) {
        selfServiceClient.openSelfServiceCase(
                payoutTransferId,
                SelfServiceClient.Type.MISSING_PAYMENT_REQUEST,
                new IndiaReceiveOnlyProfileHandler.MissingPaymentRequestPayloadDto(depositChannelReference));
        return ResponseEntity.ok("DONE");
    }

	@Secured({Permissions.ROLE_SOUTH_ASIA_DEV})
	@PostMapping(path = "/backfill-profile-id-for-transfers", consumes = "application/json")
	public ResponseEntity backfillProfileId() {
		var task = tasksService.addTask(
						new ITasksService.AddTaskRequest()
								.setTaskId(UUID.randomUUID())
								.setType(TaskType.BACKFILL_PROFILE_ID.name())
								.setData(TaskType.BACKFILL_PROFILE_ID.name().getBytes())
				);
		return ResponseEntity.ok(task.getTaskId());
	}
}
