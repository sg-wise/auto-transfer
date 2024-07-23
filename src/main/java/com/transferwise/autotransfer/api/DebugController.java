package com.transferwise.autotransfer.api;

import com.transferwise.autotransfer.client.selfservice.SelfServiceClient;
import com.transferwise.autotransfer.config.security.policy.backoffice.SouthAsiaDevPolicy;
import com.transferwise.autotransfer.receiveonly.tasks.IndiaReceiveOnlyProfileHandler;
import com.transferwise.autotransfer.tasks.TaskType;
import com.transferwise.autotransfer.util.DefaultJsonConverter;
import com.transferwise.common.baseutils.jackson.JsonConverter;
import com.transferwise.tasks.ITasksService;
import com.wise.balance.interfaces.event.v2.DepositEvent;
import com.wise.common.security.annotations.SecurityPolicy;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(path = {"/v1/debug"})
@AllArgsConstructor
@SecurityPolicy(SouthAsiaDevPolicy.class)
public class DebugController {

	private final ITasksService tasksService;
	private final JsonConverter jsonConverter = DefaultJsonConverter.instance();
    private final SelfServiceClient selfServiceClient;

	// temporary endpoint added to retrigger processing a deposit event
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

    @PostMapping(path = "/open-missing-payment-request", consumes = "application/json")
    public ResponseEntity<String> openMissingPaymentRequestSelfService(@RequestParam Long payoutTransferId, @RequestParam String depositChannelReference) {
        selfServiceClient.openSelfServiceCase(
                payoutTransferId,
                SelfServiceClient.Type.MISSING_PAYMENT_REQUEST,
                new IndiaReceiveOnlyProfileHandler.MissingPaymentRequestPayloadDto(depositChannelReference));
        return ResponseEntity.ok("DONE");
    }

	@PostMapping(path = "/replay-auto-transfer-event", consumes = "application/json")
	public ResponseEntity<List<UUID>> autoTransferReceiveOnlyDepositEvent(@RequestBody List<Long> transferIds) {
		var taskIds = transferIds.stream().map(id -> {
			var task =
				tasksService.addTask(
					new ITasksService.AddTaskRequest()
						.setTaskId(UUID.randomUUID())
						.setType(TaskType.REPLAY_AUTO_TRANSFER_CREATED_EVENT.name())
						.setSubType(id.toString())
				);
			return task.getTaskId();
		}).toList();
		return ResponseEntity.ok(taskIds);
	}
}
