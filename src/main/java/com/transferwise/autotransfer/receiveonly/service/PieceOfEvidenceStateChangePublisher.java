package com.transferwise.autotransfer.receiveonly.service;

import com.transferwise.autotransfer.service.messaging.IKafkaHelper;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceState;
import com.transferwise.verification.evidence.client.api.PieceOfEvidenceType;
import com.transferwise.verification.evidence.client.api.VerificationMethod;
import com.transferwise.verification.evidence.client.api.event.PieceOfEvidenceStateChangeEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PieceOfEvidenceStateChangePublisher {

    private static final String IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC = "EvidenceService.in.PieceOfEvidenceStateChange";

    private final IKafkaHelper kafkaHelper;

    public void publish(
        Long profileId,
        PieceOfEvidenceType pieceOfEvidenceType,
        PieceOfEvidenceState pieceOfEvidenceState,
        VerificationMethod verificationMethod
    ) {
        var event = PieceOfEvidenceStateChangeEvent.builder()
            .profileId(profileId)
            .type(pieceOfEvidenceType)
            .state(pieceOfEvidenceState)
            .verifiedBy(verificationMethod)
            .build();
        String partitionKey = String.valueOf(event.getProfileId()) + event.getType();

        kafkaHelper.sendTransactionalJsonMessage(IN_PIECE_OF_EVIDENCE_STATE_CHANGE_TOPIC, event, partitionKey);
    }

}
