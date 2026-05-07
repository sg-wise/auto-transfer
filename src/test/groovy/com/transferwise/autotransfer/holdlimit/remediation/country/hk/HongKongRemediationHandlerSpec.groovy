package com.transferwise.autotransfer.holdlimit.remediation.country.hk

import com.transferwise.autotransfer.holdlimit.remediation.action.RemediationAction
import com.transferwise.autotransfer.holdlimit.remediation.core.CountryRemediationHandler
import com.transferwise.autotransfer.holdlimit.remediation.core.HoldLimitBreachTaskType
import com.transferwise.autotransfer.holdlimit.remediation.core.RemediationContext
import com.transferwise.autotransfer.persistence.model.BreachRemediation
import com.transferwise.autotransfer.persistence.model.HoldLimitBreach
import com.transferwise.common.domain.Country
import spock.lang.Specification

class HongKongRemediationHandlerSpec extends Specification {

    RemediationContext context = Mock()
    CountryRemediationHandler handler = new HongKongRemediationHandler()

    def "should return LaunchpadTaskAction with generated task ID and EXTERNAL_BANK_ACCOUNT option"() {
        given:
        def breach = HoldLimitBreach.builder()
            .id(123L)
            .profileId(456L)
            .country(Country.HK)
            .build()

        def remediation = BreachRemediation.builder()
            .id(1L)
            .holdLimitBreachId(123L)
            .build()

        when:
        def action = handler.getRemediationAction(breach, remediation, context)

        then:
        action instanceof RemediationAction.LaunchpadTaskAction
        action.launchpadTaskId != null
        action.availableTaskOptions == [HoldLimitBreachTaskType.EXTERNAL_BANK_ACCOUNT]
    }
}
