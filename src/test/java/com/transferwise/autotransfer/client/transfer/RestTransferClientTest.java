package com.transferwise.autotransfer.client.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import com.transferwise.transfer.api.entity.ExternalReferenceDto;
import com.transferwise.transfer.api.entity.TransferDto;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RestTransferClientTest {

    private static final long TRANSFER_ID = 123L;
    private static final long PROFILE_ID = 456L;
    private final RestTransferClient client = spy(new RestTransferClient(null, null));

    @Test
    void mapsFundingFieldsFromTransfer() {
        var payinSessionId = UUID.randomUUID().toString();
        var dto = transferDto();
        dto.setExternalReferences(Set.of(
                ExternalReferenceDto.builder().type("OTHER").value("unrelated").build(),
                ExternalReferenceDto.builder().type("PAYIN_SESSION_ID").value(payinSessionId).build()));
        doReturn(Optional.of(dto)).when(client).findById(TRANSFER_ID);

        var transfer = client.findForFunding(TRANSFER_ID).orElseThrow();

        assertEquals(TRANSFER_ID, transfer.getId());
        assertEquals(PROFILE_ID, transfer.getProfileId());
        assertEquals("incoming_payment_waiting", transfer.getState());
        assertEquals(payinSessionId, transfer.getPayinSessionId());
    }

    @Test
    void mapsTransferWithoutExternalReferences() {
        doReturn(Optional.of(transferDto())).when(client).findById(TRANSFER_ID);

        var transfer = client.findForFunding(TRANSFER_ID).orElseThrow();

        assertNull(transfer.getPayinSessionId());
    }

    private static TransferDto transferDto() {
        var dto = new TransferDto();
        dto.setId(TRANSFER_ID);
        dto.setProfileId(PROFILE_ID);
        dto.setState("incoming_payment_waiting");
        return dto;
    }
}
