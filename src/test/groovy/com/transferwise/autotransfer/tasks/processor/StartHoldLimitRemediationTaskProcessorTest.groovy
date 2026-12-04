package com.transferwise.autotransfer.tasks.processor

import com.transferwise.autotransfer.factory.ProfileFactory
import com.transferwise.autotransfer.infrastructure.service.common.ProfileService
import com.transferwise.autotransfer.infrastructure.service.holdlimitexceeded.StartHoldLimitRemediation
import com.transferwise.autotransfer.model.holdlimitexceeded.StartHoldLimitRemediationCommand
import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.domain.Country
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.tasks.domain.Task
import com.transferwise.tasks.handler.interfaces.ISyncTaskProcessor
import spock.lang.Specification

class StartHoldLimitRemediationTaskProcessorTest extends Specification {

    def remediation = Mock(StartHoldLimitRemediation)
    def profiles = Mock(ProfileService)
    def options = Mock(ISystemOptionService)
    def processor = new StartHoldLimitRemediationTaskProcessor(remediation, profiles, options)

    def "disabled option skips queued Singapore remediation but allows Malaysia"() {
        given:
            def command = new StartHoldLimitRemediationCommand(123L, 100G, SiteCurrency.SGD, null, null, null, 'reservation')
            def task = new Task(data: DefaultJsonConverter.instance().fromObjectToBytes(command))

        when:
            def result = processor.process(task)

        then:
            1 * options.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true) >> false
            1 * profiles.getProfileById(123L) >> ProfileFactory.aProfileWithProperties(id: 123L, country: country)
            calls * remediation.execute(_)
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE

        where:
            country    || calls
            Country.SG || 0
            Country.MY || 1
    }

    def "enabled option processes the task without looking up the profile"() {
        given:
            def command = new StartHoldLimitRemediationCommand(123L, 100G, SiteCurrency.SGD, null, null, null, 'reservation')
            def task = new Task(data: DefaultJsonConverter.instance().fromObjectToBytes(command))

        when:
            def result = processor.process(task)

        then:
            1 * options.getBooleanValue(SystemOptions.ENABLE_SG_HOLD_LIMIT_REMEDIATION, true) >> true
            1 * remediation.execute(_)
            0 * profiles._
            result.resultCode == ISyncTaskProcessor.ProcessResult.ResultCode.DONE
    }
}
