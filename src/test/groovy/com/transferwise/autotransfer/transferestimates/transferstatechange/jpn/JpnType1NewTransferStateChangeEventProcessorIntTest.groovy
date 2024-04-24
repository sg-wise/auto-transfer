package com.transferwise.autotransfer.transferestimates.transferstatechange.jpn

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.util.SystemOptions
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.transfer.api.RequestStateName
import com.transferwise.transfer.api.TransferStateChangeEvent
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import java.text.SimpleDateFormat

import static com.transferwise.autotransfer.integration.TestFixtures.aTransferAttributeDto
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithTransferAttributes
import static com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils.aTransferStateChangeEventWithoutAttributes
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.INITIATION_FLOW
import static com.transferwise.transfer.api.entity.enums.TransferAttributeType.LICENSE_TYPE
import static org.mockito.ArgumentMatchers.any
import static org.mockito.ArgumentMatchers.anyString
import static org.mockito.ArgumentMatchers.eq
import static org.mockito.Mockito.doReturn
import static org.mockito.Mockito.never

class JpnType1NewTransferStateChangeEventProcessorIntTest extends BaseIntegrationSpec {

    @Autowired
    JpnType1NewTransferStateChangeEventProcessor jpnType1NewTransferStateChangeEventProcessor

    @Autowired
    ISystemOptionService systemOptionService

    long PROFILE_ID = 10
    long TRANSFER_ID = 120

    @Unroll
    def "handles Jpn Type 1 transfers with NEW state based on rollout percentage"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW,
                licenseTypeAttributeValue);
            doReturn(type1RolloutState).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
            doReturn(Set.of("gmo-bank")).when(systemOptionServiceSpy).getOptionAsSet(eq(SystemOptions.JPN_TYPE1_EXCLUDED_CLIENT_KEYS),
                any());
        when:
            var result = jpnType1NewTransferStateChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            assert shouldBeProcessed == result
        where:
            type1RolloutState      | licenseTypeAttributeValue        | shouldBeProcessed
            ""                     | TransferAttributeValue.JP_TYPE_1 | false
            JpnType1Service.LIVE   | TransferAttributeValue.JP_TYPE_1 | true
            JpnType1Service.SHADOW | TransferAttributeValue.JP_TYPE_1 | true
            JpnType1Service.LIVE   | TransferAttributeValue.JP_TYPE_2 | false
            JpnType1Service.SHADOW | TransferAttributeValue.JP_TYPE_2 | true
            JpnType1Service.LIVE   | null                             | false
            JpnType1Service.SHADOW | null                             | false
    }

    def "does not handle depo-no-order events"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW,
                TransferAttributeValue.JP_TYPE_1);
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
            doReturn(Set.of("gmo-bank")).when(systemOptionServiceSpy).getOptionAsSet(eq(SystemOptions.JPN_TYPE1_EXCLUDED_CLIENT_KEYS),
                any());

            event.transferSnapshot.clientKey = clientKey
            event.transferSnapshot.paymentReference = paymentReference
        when:
            var result = jpnType1NewTransferStateChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:

            assert shouldProcess == result
            if (!shouldProcess) {
                Mockito.verify(systemOptionServiceSpy, never()).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                    any())                                                                                                    || true
            }

        where:
            clientKey        | paymentReference | shouldProcess

            "auto-transfer"  | "AutoCredit"    | false
            "auto-transfer"  | "AutoRefund"    | false
            "auto-transfer"  | "any-reference" | true
            "auto-transfer"  | ""              | true
            "auto-transfer"  | null            | true

            "any-client-key" | "AutoCredit"    | true
            "any-client-key" | "AutoRefund"    | true
            "any-client-key" | "any-reference" | true

            "gmo-bank"       | "any-reference" | false

            null             | "any-reference" | true

    }

    def "does not handle bank-details-payment"() {
        given:
            def attributes = null
            if (initiationFlow == null) {
                attributes = List.of(aTransferAttributeDto(LICENSE_TYPE, TransferAttributeValue.JP_TYPE_1))
            } else {
                attributes = List.of(aTransferAttributeDto(LICENSE_TYPE, TransferAttributeValue.JP_TYPE_1),
                    aTransferAttributeDto(INITIATION_FLOW, initiationFlow))
            }

            TransferStateChangeEvent event = aTransferStateChangeEventWithTransferAttributes(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW,
                attributes)

            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));

            event.transferSnapshot.clientKey = clientKey
        when:
            var result = jpnType1NewTransferStateChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:

            assert shouldProcess == result
            if (!shouldProcess) {
                Mockito.verify(systemOptionServiceSpy, never()).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                    any())                                                                                                    || true
            }

        where:
            clientKey              | initiationFlow                                  | shouldProcess
            "bank-details-payment" | TransferAttributeValue.BALANCE_INCOMING_DEPOSIT | false
            "bank-details-payment" | TransferAttributeValue.REGULAR                  | true
            "bank-details-payment" | null                                            | true
    }

    @Unroll
    def "handles transfers only created after rollout date"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW,
                TransferAttributeValue.JP_TYPE_1);
            event.transferSnapshot.submitTime = new SimpleDateFormat("yyyy-MM-dd").parse(transferSubmitTime);
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
            doReturn(rollOutDateSystemOption).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ROLLOUT_DATE),
                anyString());
        when:
            var result = jpnType1NewTransferStateChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            assert shouldBeProcessed == result
        where:
            rollOutDateSystemOption | transferSubmitTime | shouldBeProcessed
            "2024-04-16"            | "2024-04-15"       | false
            "2024-04-16"            | "2024-04-16"       | true
            "2024-04-16"            | "2024-04-17"       | true
    }

    def "should not handle non Jpn transfers with NEW state even if completely rolled out"() {
        given:
            TransferStateChangeEvent event = aTransferStateChangeEventWithoutAttributes(PROFILE_ID, TRANSFER_ID, RequestStateName.NEW);
            doReturn(JpnType1Service.LIVE).when(systemOptionServiceSpy).getStringValue(eq(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE),
                eq(""));
        when:
            var result = jpnType1NewTransferStateChangeEventProcessor.handlesTransferStateChangeEvent(event);
        then:
            assert !result
    }
}
