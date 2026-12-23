package com.transferwise.autotransfer.api

import com.transferwise.autotransfer.config.security.Roles
import com.transferwise.autotransfer.integration.common.BaseControllerSpec
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import spock.lang.Unroll

class TwTasksManagementIntSpec extends BaseControllerSpec {

    @Unroll
    def "getTasksInError returns #expectedStatus for #role"() {
        expect:
        webTestClient.post()
                .uri("/v1/twTasks/getTasksInError")
                .contentType(MediaType.APPLICATION_JSON)
                .body([maxCount: 10])
                .headers(getBackofficeHeaders(role))
                .exchange()
                .expectStatus().isEqualTo(expectedStatus)

        where:
        role                                  | expectedStatus
        "ROLE_AUTO_TRANSFER_TW_TASK_EXECUTE"  | HttpStatus.OK
        Roles.ROLE_SOUTH_ASIA_DEV             | HttpStatus.OK
        "ROLE_AUTO_TRANSFER_TW_TASK_READ"     | HttpStatus.FORBIDDEN
        Roles.ROLE_TEAM_EAST_ASIA             | HttpStatus.FORBIDDEN
    }

    @Unroll
    def "resumeTasksImmediately returns #expectedStatus for #role"() {
        expect:
        webTestClient.post()
                .uri("/v1/twTasks/resumeTasksImmediately")
                .contentType(MediaType.APPLICATION_JSON)
                .body([taskVersionIds: []])
                .headers(getBackofficeHeaders(role))
                .exchange()
                .expectStatus().isEqualTo(expectedStatus)

        where:
        role                                  | expectedStatus
        "ROLE_AUTO_TRANSFER_TW_TASK_EXECUTE"  | HttpStatus.OK
        Roles.ROLE_SOUTH_ASIA_DEV             | HttpStatus.OK
        "ROLE_AUTO_TRANSFER_TW_TASK_READ"     | HttpStatus.FORBIDDEN
        Roles.ROLE_TEAM_EAST_ASIA             | HttpStatus.FORBIDDEN
    }

    @Unroll
    def "getTaskData returns #expectedStatus for #roles"() {
        expect:
        webTestClient.get()
                .uri("/v1/twTasks/task/${UUID.randomUUID()}/data")
                .headers(getBackofficeHeaders(roles))
                .exchange()
                .expectStatus().isEqualTo(expectedStatus)

        where:
        roles                                                                     | expectedStatus
        ["ROLE_AUTO_TRANSFER_TW_TASK_EXECUTE", "ROLE_AUTO_TRANSFER_TW_TASK_READ"] | HttpStatus.OK
        [Roles.ROLE_SOUTH_ASIA_DEV]                                               | HttpStatus.OK
        ["ROLE_AUTO_TRANSFER_TW_TASK_READ"]                                       | HttpStatus.FORBIDDEN
        ["ROLE_AUTO_TRANSFER_TW_TASK_EXECUTE"]                                    | HttpStatus.FORBIDDEN
        [Roles.ROLE_TEAM_EAST_ASIA]                                               | HttpStatus.FORBIDDEN
    }
}
