package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount;
import org.springframework.data.repository.CrudRepository;

import java.util.List;
import java.util.Optional;

public interface ProfileReceiveOnlyAccountRepository extends CrudRepository<ProfileReceiveOnlyAccount, Long> {
    Optional<ProfileReceiveOnlyAccount> findByProfileIdAndRecipientId(Long profileId, Long recipientId);

    Optional<ProfileReceiveOnlyAccount> findByProfileIdAndActiveIsTrue(Long profileId);

    List<ProfileReceiveOnlyAccount> findAllByProfileIdOrderById(Long profileId);

    boolean existsByProfileIdAndCcyAndActiveIsTrue(Long profileId, String ccy);
}
