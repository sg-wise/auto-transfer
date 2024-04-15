package com.transferwise.autotransfer.transferestimates.service

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto
import com.transferwise.autotransfer.transferestimates.service.jpn.JpnType1Service
import com.transferwise.autotransfer.transferestimates.utils.TransferEstimatesUtils
import com.transferwise.autotransfer.transferestimates.utils.jpn.JpnType1Utils
import com.transferwise.common.baseutils.clock.ClockHolder
import com.transferwise.common.systemoption.domain.ISystemOptionService
import com.transferwise.japan.type1.interfaces.FilterType1TransferRequestDto
import com.transferwise.japan.type1.interfaces.JpnType1TransferDto
import com.transferwise.japan.type1.interfaces.SaveType1TransferRequestDto
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2
import com.transferwise.transfer.api.TransferStateChangeEvent
import reactor.core.publisher.Mono
import spock.lang.Specification
import spock.lang.Unroll

import java.time.ZonedDateTime

class JpnType1ServiceTest extends Specification {
    private JpnType1Service jpnType1Service;
    private ISystemOptionService systemOptionService = Mock(ISystemOptionService)
    private JapanVerificationServiceClientV2 japanVerificationServiceClientV2 = Mock(JapanVerificationServiceClientV2)

    final long TRANSFER_ID = 1
    final long PROFILE_ID = 100

    def setup() {
        jpnType1Service = new JpnType1Service(systemOptionService, japanVerificationServiceClientV2);
    }

    @Unroll
    def "validate isJpnType1 returns correct value"() {
        given:
            TransferStateChangeEvent event = TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute()
            TransferStateChangeEvent eventWithoutAttribute = TransferEstimatesUtils.aTransferStateChangeEventWithoutAttributes()
        when:
            boolean result = jpnType1Service.isJpnType1Event(event);
            boolean resultEventWithoutAttribute = jpnType1Service.isJpnType1Event(eventWithoutAttribute);
        then:
            result
            !resultEventWithoutAttribute
    }

    def "validate findType1 transfer"() {
        given:
            japanVerificationServiceClientV2.filterType1Transfers(_ as FilterType1TransferRequestDto) >> Mono.just(
                JpnType1Utils.aJpnType1TransferDtoListApiResponse())
        when:
            JpnType1TransferDto transferDto = jpnType1Service.findType1TransferByTransferId(100L);
        then:
            assert transferDto != null
            assert transferDto.getId() == 1
    }

    def "validate saveType1Transfer"() {
        given:
            japanVerificationServiceClientV2.saveType1Transfer(PROFILE_ID, TRANSFER_ID,
                _ as SaveType1TransferRequestDto) >> Mono.just(JpnType1Utils.aJpnType1TransferDtoApiResponse())

            TransferStateChangeEvent event = TransferEstimatesUtils.aTransferStateChangeEventWithLicenseTypeAttribute(PROFILE_ID, TRANSFER_ID)
            ScheduleEstimateValidationDto dto = ScheduleEstimateValidationDto.builder().estimatedTime(
                ZonedDateTime.now(ClockHolder.getClock())).build()
        when:
            JpnType1TransferDto transferDto = jpnType1Service.saveType1Transfer(event, dto);
        then:
            assert transferDto != null
            assert transferDto.getId() == 1
    }

}
