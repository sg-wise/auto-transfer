CREATE UNIQUE INDEX auto_transfer_idx_profile_id_flow_type_india_ipkyc
    ON auto_transfer (profile_id, flow_type)
    WHERE flow_type = 'INDIA_IN_PERSON_KYC_DEFERRED_TOPUP';
