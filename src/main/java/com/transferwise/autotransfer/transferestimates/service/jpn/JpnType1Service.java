package com.transferwise.autotransfer.transferestimates.service.jpn;

import com.transferwise.autotransfer.transferestimates.dto.ScheduleEstimateValidationDto;
import com.transferwise.autotransfer.transferestimates.exception.TransferEstimatesRequiredFieldMissingException;
import com.transferwise.autotransfer.transferestimates.exception.jpn.JpnType1ProcessingException;
import com.transferwise.autotransfer.util.SystemOptions;
import com.transferwise.common.systemoption.domain.ISystemOptionService;
import com.transferwise.japan.apiutils.ApiResponse;
import com.transferwise.japan.type1.interfaces.FilterType1TransferRequestDto;
import com.transferwise.japan.type1.interfaces.JpnType1TransferDto;
import com.transferwise.japan.type1.interfaces.SaveType1TransferRequestDto;
import com.transferwise.japan.type1.interfaces.UpdateType1TransferRequestDto;
import com.transferwise.japan.type1.interfaces.enums.JpnType1TransferStatus;
import com.transferwise.japan.verification.client.JapanVerificationServiceClientV2;
import com.transferwise.transfer.api.TransferStateChangeEvent;
import com.transferwise.transfer.api.entity.TransferDto;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.text.SimpleDateFormat;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class JpnType1Service {
    private final ISystemOptionService systemOptionService;
    private final JapanVerificationServiceClientV2 japanVerificationServiceClientV2;
    public static final String LIVE = "live";
    public static final String SHADOW = "shadow";

    public boolean isJpnType1EstimateRunningInShadowOrLiveMode() {
        String rolloutState = systemOptionService.getStringValue(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE, "");
        return List.of(LIVE, SHADOW)
            .contains(rolloutState);
    }

    public boolean isJpnType1EstimateValidationLive() {
        String rolloutState = systemOptionService.getStringValue(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE, "");
        return LIVE.equals(rolloutState);
    }

    public boolean isJpnType1EstimateValidationRunningInShadowMode() {
        String rolloutState = systemOptionService.getStringValue(SystemOptions.JPN_TYPE1_ESTIMATE_VALIDATION_ROLLOUT_STATE, "");
        return SHADOW.equals(rolloutState);
    }

    public boolean isJpnType1Event(TransferStateChangeEvent event) {
        TransferAttributeValue licenseTypeAttributeValue = findLicenseTypeAttributeValue(event);
        if (licenseTypeAttributeValue == null) {
            return false;
        }

        return TransferAttributeValue.JP_TYPE_1 == licenseTypeAttributeValue;
    }

    public boolean isJpnType1OrType2Event(TransferStateChangeEvent event) {
        TransferAttributeValue licenseTypeAttributeValue = findLicenseTypeAttributeValue(event);
        if (licenseTypeAttributeValue == null) {
            return false;
        }

        return List.of(TransferAttributeValue.JP_TYPE_1, TransferAttributeValue.JP_TYPE_2)
            .contains(licenseTypeAttributeValue);
    }

    public boolean isJpnType1Transfer(TransferDto transferDto) {
        TransferAttributeValue licenseTypeAttributeValue = findLicenseTypeAttributeValueFromTransferDto(transferDto);
        return TransferAttributeValue.JP_TYPE_1 == licenseTypeAttributeValue;
    }

    private TransferAttributeValue findLicenseTypeAttributeValue(TransferStateChangeEvent event) {
        if (event.getTransferSnapshot() == null || CollectionUtils.isEmpty(event.getTransferSnapshot()
            .getAttributes())) {
            return null;
        }

        return findLicenseTypeAttributeValueFromTransferDto(event.getTransferSnapshot());

    }

    @Nullable
    private static TransferAttributeValue findLicenseTypeAttributeValueFromTransferDto(TransferDto transferDto) {
        if (CollectionUtils.isEmpty(transferDto.getAttributes())) {
            return null;
        }

        return getTransferAttributeValue(transferDto, TransferAttributeType.LICENSE_TYPE);
    }

    public JpnType1TransferDto saveType1Transfer(TransferStateChangeEvent event,
                                                 ScheduleEstimateValidationDto scheduleEstimateValidationDto) {
        TransferDto transferDto = event.getTransferSnapshot();
        if (transferDto == null) {
            throw new TransferEstimatesRequiredFieldMissingException("Transfer DTO not found for event with transfer ID: #" + event.getTransferId());
        }

        if (!isJpnType1Transfer(transferDto)) {
            log.info("[saveType1Transfer] Not persisting the transfer to DB, since it is not type 1. TransferID: #{}", transferDto.getId());
            return null;
        }

        if (transferDto.getProfileId() == null) {
            throw new TransferEstimatesRequiredFieldMissingException(
                "Profile ID is required for persisting data in JVS for event with transfer ID: #" + event.getTransferId());
        }

        SaveType1TransferRequestDto dto = buildSaveType1TransferRequest(event, transferDto, scheduleEstimateValidationDto);
        ApiResponse<JpnType1TransferDto> response =
            japanVerificationServiceClientV2.saveType1Transfer(transferDto.getProfileId(), event.getTransferId(), dto)
                .block();
        if (response != null && response.getData() != null) {
            log.info("[saveType1Transfer] Saved type1 transfer details for transfer #{}", event.getTransferId());
            return response.getData();
        }
        throw new JpnType1ProcessingException("Unable to persist details in JVS for transfer #" + event.getTransferId());
    }

    public JpnType1TransferDto findType1TransferByTransferId(long transferId) {
        FilterType1TransferRequestDto filterType1TransferRequestDto = FilterType1TransferRequestDto.builder()
            .transferId(transferId)
            .build();
        ApiResponse<List<JpnType1TransferDto>> response = japanVerificationServiceClientV2.filterType1Transfers(filterType1TransferRequestDto)
            .block();
        if (response != null && response.getData() != null) {
            List<JpnType1TransferDto> jpnType1Transfers = response.getData();
            if (!CollectionUtils.isEmpty(jpnType1Transfers)) {
                log.info("[findType1TransferByTransferId] Found {} type 1 transfers for transfer id: #{}", jpnType1Transfers.size(), transferId);
                return jpnType1Transfers.get(0);
            }
        }

        if (response != null) {
            log.warn("Unable to fetch type 1 transfer for transferID: #{}, data {}, error {}", transferId, response.getData(), response.getError());
        }

        throw new JpnType1ProcessingException("Unable to fetch type 1 transfers for transfer " + transferId);
    }

    public JpnType1TransferDto updateType1TransferState(Long jpnType1TransferId,
                                                        JpnType1TransferStatus jpnType1TransferStatus) {
        UpdateType1TransferRequestDto updateType1TransferRequestDto = UpdateType1TransferRequestDto.builder()
            .type1TransferState(jpnType1TransferStatus)
            .build();
        ApiResponse<JpnType1TransferDto> response =
            japanVerificationServiceClientV2.updateType1Transfer(jpnType1TransferId, updateType1TransferRequestDto)
                .block();
        if (response != null && response.getData() != null) {
            JpnType1TransferDto jpnType1TransferDto = response.getData();
            log.info("Updated type1 transfer state to {} for transfer with id #{}", jpnType1TransferStatus, jpnType1TransferDto.getTransferId());
            return jpnType1TransferDto;
        }
        throw new JpnType1ProcessingException("Unable to update type 1 transfers for jpn type 1 transfer #" + jpnType1TransferId);
    }

    @NotNull
    private static SaveType1TransferRequestDto buildSaveType1TransferRequest(TransferStateChangeEvent event,
                                                                             TransferDto transferDto,
                                                                             ScheduleEstimateValidationDto scheduleEstimateValidationDto) {
        SaveType1TransferRequestDto dto = new SaveType1TransferRequestDto();
        dto.setSourceCurrency(transferDto.getSourceCurrency());
        dto.setSourceAmount(transferDto.getSourceValue());
        dto.setTargetCurrency(transferDto.getTargetCurrency());
        dto.setTransferReceivedTime(event.getEventTime()
            .toInstant()
            .atZone(ZoneId.systemDefault()));
        dto.setPromisedDeliveryTime(scheduleEstimateValidationDto.getEstimatedTime());
        dto.setJpnType1TransferStatus(JpnType1TransferStatus.TRANSFER_CREATED);
        return dto;
    }

    public boolean isEventSupportedForJpnType1(TransferStateChangeEvent event) {

        if (isBalanceIncomingDeposit(event)) {
            log.info("[Event not supported for Type 1 processing] Balance incoming deposit. TransferID: #{}", event.getTransferId());
            return false;
        }

        if (isAutoCreditOrAutoRefund(event)) {
            log.info("[Event not supported for Type 1 processing] Auto-refund or auto-credit transfer. TransferID: #{}", event.getTransferId());
            return false;
        }

        if (isClientKeyExcludedFromProcessing(event)) {
            log.info("[Event not supported for Type 1 processing] Client key [{}] excluded from processing. TransferID: #{}",
                event.getTransferSnapshot()
                    .getClientKey(), event.getTransferId());
            return false;
        }

        return true;
    }

    private boolean isClientKeyExcludedFromProcessing(TransferStateChangeEvent event) {
        if (event.getTransferSnapshot().getClientKey() == null) {
            return false;
        }

        Set<String> disabledClientKeys = systemOptionService.getOptionAsSet(SystemOptions.JPN_TYPE1_EXCLUDED_CLIENT_KEYS, Set.of("gmo-bank"));
        if (disabledClientKeys == null) {
            return false;
        }

        if (disabledClientKeys.contains(event.getTransferSnapshot()
            .getClientKey())) {
            log.info("[Event not supported for Type 1 processing] Client key for transfer is excluded from processing {}, is {}", event.getTransferId(),
                event.getTransferSnapshot()
                    .getClientKey());
            return true;
        }
        return false;
    }

    private static boolean isBalanceIncomingDeposit(TransferStateChangeEvent event) {
        if (event.getTransferSnapshot() == null || event.getTransferSnapshot()
            .getClientKey() == null) {
            return false;
        }

        return "bank-details-payment".equalsIgnoreCase(event.getTransferSnapshot()
            .getClientKey()) && getTransferAttributeValue(event.getTransferSnapshot(), TransferAttributeType.INITIATION_FLOW) ==
            TransferAttributeValue.BALANCE_INCOMING_DEPOSIT;
    }

    private static boolean isAutoCreditOrAutoRefund(TransferStateChangeEvent event) {
        if (event.getTransferSnapshot()
            .getPaymentReference() == null) {
            return false;
        }

        return "auto-transfer".equalsIgnoreCase(event.getTransferSnapshot()
            .getClientKey()) && List.of("AutoCredit", "AutoRefund")
            .contains(event.getTransferSnapshot()
                .getPaymentReference());
    }

    private static @Nullable TransferAttributeValue getTransferAttributeValue(TransferDto event,
                                                                              TransferAttributeType transferAttributeType) {
        return event.getAttributes()
            .stream()
            .filter(attribute -> transferAttributeType.name()
                .equals(attribute.getType()))
            .findFirst()
            .map(transferAttributeDto -> TransferAttributeValue.valueOf(transferAttributeDto.getValue()))
            .orElse(null);
    }

    public boolean isTransferCreatedBeforeRollout(TransferDto dto) {
        String rolloutDateString = systemOptionService.getStringValue(SystemOptions.JPN_TYPE1_ROLLOUT_DATE, "2024-04-15");
        try {
            Date rolloutDate = new SimpleDateFormat("yyyy-MM-dd").parse(rolloutDateString);
            return rolloutDate.compareTo(dto.getSubmitTime()) > 0;
        } catch (Exception ex) {
            log.warn("Error while checking rollout date for transfer " + dto.getId(), ex);
            return false;
        }
    }
}
