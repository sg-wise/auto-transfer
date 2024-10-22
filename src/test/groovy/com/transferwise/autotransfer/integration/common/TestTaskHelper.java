package com.transferwise.autotransfer.integration.common;

import com.transferwise.common.baseutils.transactionsmanagement.ITransactionsHelper;
import com.transferwise.tasks.ITaskDataSerializer;
import com.transferwise.tasks.ITasksService;
import com.transferwise.tasks.domain.Task;
import com.transferwise.tasks.domain.TaskStatus;
import com.transferwise.tasks.test.ITestTasksService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.mutable.MutableObject;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Predicate;

import static org.awaitility.Awaitility.await;

@Slf4j
@Component
@RequiredArgsConstructor
public class TestTaskHelper {

    @Getter
    private final ITestTasksService tasksService;
    private final ITransactionsHelper transactionsHelper;
    private final ITaskDataSerializer taskDataSerializer;

    public void resetTasks() {
        transactionsHelper.withTransaction().call(() -> {
            tasksService.reset();
            return null;
        });
    }

    public void makeDelayedTasksInstant() {
        tasksService.interceptNewTasks((r) -> {
            r.setRunAfterTime(null);
            return false;
        });
    }

    public MutableObject<Boolean> interceptAndBlockTaskType(String type) {
        MutableObject<Boolean> taskIntercepted = new MutableObject<>(false);
        this.tasksService.interceptNewTasks((addTaskRequest -> {
            if (type.equals(addTaskRequest.getType())) {
                taskIntercepted.setValue(true);
                return true; // Block the task creation
            }
            return false;
        }));
        return taskIntercepted;
    }

    public void resetMakingDelayedTasksInstant() {
        tasksService.interceptNewTasks(null);
    }

    public MutableObject<Boolean> interceptAndResumeTask(Predicate<ITasksService.AddTaskRequest> interceptPredicate) {
        MutableObject<Boolean> taskIntercepted = new MutableObject<>(false);
        this.tasksService.interceptNewTasks((addTaskRequest -> {
            if(interceptPredicate.test(addTaskRequest)) {
                taskIntercepted.setValue(true);
                addTaskRequest.setRunAfterTime(null); // resume task immediately
            }
            return false;
        }));
        return taskIntercepted;
    }

    public void submitTask(String type, String subtype, Object payload) {
        submitTask(null, type, subtype, payload);
    }

    public void submitTask(String uniqueKey, String type, String subtype, Object payload) {
        transactionsHelper.withTransaction().call(() -> {
            ITasksService.AddTaskRequest request = new ITasksService.AddTaskRequest();
            request.setData(taskDataSerializer.serializeToJson(payload));
            request.setType(type);
            request.setSubType(subtype);
            if (uniqueKey != null) {
                request.setUniqueKey(uniqueKey);
            }
            tasksService.addTask(request);
            return null;
        });
    }

    public List<Task> waitForTaskToBeEnqueued(String type, String subtype) {
        return waitForTaskToBeEnqueued(type, subtype, 10);
    }

    public List<Task> waitForTaskToBeEnqueued(String type, String subtype, int maxWaitSeconds) {
        return transactionsHelper.withTransaction().call(() -> {
            await().atMost(Duration.of(maxWaitSeconds, ChronoUnit.SECONDS)).until(() ->
                !tasksService.getTasks(type, subtype).isEmpty()
            );
            return tasksService.getTasks(type, subtype);
        });
    }

    public void waitForTaskToFinish(String type, String subtype) {
        waitForTaskToFinish(type, subtype, 10);
    }

    public void waitForTaskToFinish(String type, String subtype, int maxWaitSeconds) {
        transactionsHelper.withTransaction().asNew().call(() -> {
            await().atMost(Duration.of(maxWaitSeconds, ChronoUnit.SECONDS))
                .until(() -> !tasksService.getFinishedTasks(type, subtype).isEmpty());
            return null;
        });
    }

    public void waitForTaskToRetry(String type, String subtype, int maxWaitSeconds) {
        transactionsHelper.withTransaction().asNew().call(() -> {
            await().atMost(Duration.of(maxWaitSeconds, ChronoUnit.SECONDS))
                    .until(() -> !tasksService.getTasks(type, subtype, TaskStatus.WAITING).isEmpty());
            return null;
        });
    }

    public void resetAndDeleteTasksWithType(String type) {
        tasksService.resetAndDeleteTasksWithTypes(type);
    }

}
