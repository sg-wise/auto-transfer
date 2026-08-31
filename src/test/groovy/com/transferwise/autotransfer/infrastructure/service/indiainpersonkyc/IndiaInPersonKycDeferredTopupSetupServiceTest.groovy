package com.transferwise.autotransfer.infrastructure.service.indiainpersonkyc

import com.transferwise.autotransfer.api.indiainpersonkyc.IndiaInPersonKycDeferredTopupSetupRequest
import com.transferwise.autotransfer.tasks.TaskType
import com.transferwise.tasks.ITasksService
import spock.lang.Specification

class IndiaInPersonKycDeferredTopupSetupServiceTest extends Specification {

    IndiaInPersonKycDeferredTopupSetupService service

    ITasksService tasksService = Mock()

    static final Long PROFILE_ID = 12345L
    static final UUID END_TO_END_ID = UUID.randomUUID()

    def setup() {
        service = new IndiaInPersonKycDeferredTopupSetupService(tasksService)
    }

    def "createTask creates a TW task with endToEndId as taskId and correct type"() {
        given:
            def request = buildRequest()
        when:
            service.createTask(request)
        then:
            1 * tasksService.addTask({ ITasksService.AddTaskRequest addTaskRequest ->
                addTaskRequest.taskId == END_TO_END_ID &&
                addTaskRequest.type == TaskType.INDIA_IN_PERSON_KYC_DEFERRED_TOPUP_SETUP.name() &&
                addTaskRequest.data != null
            }) >> new ITasksService.AddTaskResponse().setResult(ITasksService.AddTaskResponse.Result.OK).setTaskId(END_TO_END_ID)
    }

    def "createTask succeeds without exception when task already exists"() {
        given:
            def request = buildRequest()
        when:
            service.createTask(request)
        then:
            1 * tasksService.addTask(_) >> new ITasksService.AddTaskResponse().setResult(ITasksService.AddTaskResponse.Result.ALREADY_EXISTS)
            noExceptionThrown()
    }

    def "createTask serializes command with all fields from request"() {
        given:
            def request = buildRequest()
        when:
            service.createTask(request)
        then:
            1 * tasksService.addTask({ ITasksService.AddTaskRequest addTaskRequest ->
                addTaskRequest.taskId == END_TO_END_ID &&
                new String(addTaskRequest.data).contains('"profileId":12345') &&
                new String(addTaskRequest.data).contains('"sourceCurrency":"GBP"') &&
                new String(addTaskRequest.data).contains('"targetCurrency":"INR"') &&
                new String(addTaskRequest.data).contains(END_TO_END_ID.toString())
            }) >> new ITasksService.AddTaskResponse().setResult(ITasksService.AddTaskResponse.Result.OK).setTaskId(END_TO_END_ID)
    }

    def "createTask propagates exception when tasksService fails"() {
        given:
            def request = buildRequest()
        when:
            service.createTask(request)
        then:
            1 * tasksService.addTask(_) >> { throw new RuntimeException("Task service unavailable") }
            thrown(RuntimeException)
    }

    def "concurrent calls with same endToEndId: second call returns ALREADY_EXISTS gracefully"() {
        given:
            def request = buildRequest()
        when: "first call creates the task"
            service.createTask(request)
        then:
            1 * tasksService.addTask({ it.taskId == END_TO_END_ID }) >> new ITasksService.AddTaskResponse()
                .setResult(ITasksService.AddTaskResponse.Result.OK).setTaskId(END_TO_END_ID)
        when: "second call with same endToEndId"
            service.createTask(request)
        then:
            1 * tasksService.addTask({ it.taskId == END_TO_END_ID }) >> new ITasksService.AddTaskResponse()
                .setResult(ITasksService.AddTaskResponse.Result.ALREADY_EXISTS)
            noExceptionThrown()
    }

    private IndiaInPersonKycDeferredTopupSetupRequest buildRequest() {
        return IndiaInPersonKycDeferredTopupSetupRequest.builder()
            .profileId(PROFILE_ID)
            .sourceCurrency("GBP")
            .targetCurrency("INR")
            .targetAmount(new BigDecimal("50000.00"))
            .endToEndId(END_TO_END_ID)
            .build()
    }
}
