package com.transferwise.autotransfer.client.payin;

import static com.transferwise.autotransfer.client.payin.SessionBalanceFundingToggle.SESSION_BASED_BALANCE_FUNDING;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.transferwise.autotransfer.client.feature.FeatureGateway;
import com.transferwise.feature.apiclient.client.FeatureServiceClient;
import com.transferwise.feature.interfaces.dto.AssignmentDTO;
import org.junit.jupiter.api.Test;

class SessionBalanceFundingToggleTest {

    @Test
    void allocatesEachProfileAndUsesTheReturnedAssignment() {
        var client = mock(FeatureServiceClient.class);
        var toggle = new SessionBalanceFundingToggle(new FeatureGateway(client));
        when(client.assignForProfile(SESSION_BASED_BALANCE_FUNDING, 100L))
            .thenReturn(AssignmentDTO.buildEnabled(SESSION_BASED_BALANCE_FUNDING, 1));
        when(client.assignForProfile(SESSION_BASED_BALANCE_FUNDING, 200L))
            .thenReturn(AssignmentDTO.buildDisabled(SESSION_BASED_BALANCE_FUNDING));
        when(client.assignForProfile(SESSION_BASED_BALANCE_FUNDING, 300L))
            .thenReturn(AssignmentDTO.buildFailed(SESSION_BASED_BALANCE_FUNDING));

        assertTrue(toggle.isEnabled(100L));
        assertFalse(toggle.isEnabled(200L));
        assertFalse(toggle.isEnabled(300L));

        verify(client).assignForProfile(SESSION_BASED_BALANCE_FUNDING, 100L);
        verify(client).assignForProfile(SESSION_BASED_BALANCE_FUNDING, 200L);
        verify(client).assignForProfile(SESSION_BASED_BALANCE_FUNDING, 300L);
        verifyNoMoreInteractions(client);
    }
}
