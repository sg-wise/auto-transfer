DROP INDEX IF EXISTS auto_transfer_idx_profile_id_flow_type_india_ipkyc;

CREATE UNIQUE INDEX auto_transfer_idx_profile_flow_source_event_india_ipkyc
    ON auto_transfer (profile_id, flow_type, source_event_id)
    WHERE flow_type = 'INDIA_IN_PERSON_KYC_DEFERRED_TOPUP';
