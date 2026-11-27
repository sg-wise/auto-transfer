package com.transferwise.autotransfer.receiveonly.service;

import com.transferwise.account.interfaces.v2.Account;
import com.transferwise.accountdetails.client.v2.exceptions.AccountDetailsClientV2Exception;
import com.transferwise.autotransfer.client.accountdetails.AccountDetailsClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountError;
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest;
import com.transferwise.autotransfer.persistence.model.ProfileReceiveOnlyAccount;
import com.transferwise.autotransfer.persistence.repository.ProfileReceiveOnlyAccountRepository;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.profile.interfaces.Profile;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.relational.core.conversion.DbActionExecutionException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Service
@AllArgsConstructor
public class ReceiveOnlyAccountService {

    private final ProfileReceiveOnlyAccountRepository profileReceiveOnlyAccountRepository;
    private final AccountDetailsClient accountDetailsClient;
    private final List<ReceiveOnlyAccountDetailsHandler> receiveOnlyAccountDetailsHandlerList;
    @Qualifier("cached")
    private final ProfileClient profileClient;

    public ProfileReceiveOnlyAccount setReceiveOnlyBankAccountForProfile(Long profileId, Long accountId) {
        getReceiveOnlyBankAccountMappingForProfile(profileId).ifPresent(profileReceiveOnlyAccount -> {
            throw new IllegalArgumentException("Active receive only account already exists for profileId: " + profileId
                + " with currency " + profileReceiveOnlyAccount.getCcy() + " and recipientId: " + profileReceiveOnlyAccount.getRecipientId());
        });

        var account = accountDetailsClient.getAccount(accountId);
        if (account == null) {
            throw new IllegalArgumentException("Account not found for accountId: " + accountId);
        }

        if (!Objects.equals(account.getProfileId(), profileId)) {
            throw new IllegalArgumentException("Account does not belong to profileId: " + profileId);
        }

        var handler = getHandler(SiteCurrency.valueOf(account.getCurrency()), account.getType());

        var profileReceiveOnlyAccount = saveProfileAccountDetailsMapping(profileId, account);

        handler.postCreateAccount(profileId);

        return profileReceiveOnlyAccount;
    }

    public ProfileReceiveOnlyAccount setReceiveOnlyBankAccountForProfile(
        Long profileId,
        CreateReceiveOnlyAccountRequest createReceiveOnlyAccountRequest
    ) throws ReceiveOnlyAccountValidationException {

        SiteCurrency currency = SiteCurrency.valueOf(createReceiveOnlyAccountRequest.getCurrency());
        log.info("Received receive-only account creation request for profileId: {}, currency: {}, accountDetailsType: {}",
            profileId, currency, createReceiveOnlyAccountRequest.getAccountDetailsType());

        Profile profile = profileClient.getProfileById(profileId);

        getReceiveOnlyBankAccountMappingForProfile(profile.getId()).ifPresent(profileReceiveOnlyAccount -> {
            throw new IllegalArgumentException("Active receive only account already exists for profileId: " + profile.getId()
                + " with currency " + profileReceiveOnlyAccount.getCcy() + " and recipientId: " + profileReceiveOnlyAccount.getRecipientId());
        });

        ReceiveOnlyAccountDetailsHandler handler = getHandler(currency, createReceiveOnlyAccountRequest.getAccountDetailsType());
        handler.validateAccountDetails(createReceiveOnlyAccountRequest, profile);
        Account account = handler.generateAccountDetails(createReceiveOnlyAccountRequest, profile);

        try {
            account = accountDetailsClient.createAccount(account, handler.getCreateAccountRequestConfiguration());
        } catch (AccountDetailsClientV2Exception ex) {
            var error = CreateReceiveOnlyAccountError.from(ex.getResponse());
            throw new ReceiveOnlyAccountValidationException(error);
        } catch (Exception e) {
            throw new RuntimeException("Failed to create account for profileId: " + profile.getId(), e);
        }

        ProfileReceiveOnlyAccount profileReceiveOnlyAccount = saveProfileAccountDetailsMapping(profile.getId(), account);
        log.info("Created receive only account for profileId: {}, recipientId: {}", profile.getId(), profileReceiveOnlyAccount.getRecipientId());

        handler.postCreateAccount(profileId);

        return profileReceiveOnlyAccount;
    }

    public Optional<ProfileReceiveOnlyAccount> getReceiveOnlyBankAccountMappingForProfile(Long profileId) {
        return profileReceiveOnlyAccountRepository.findByProfileIdAndActiveIsTrue(profileId);
    }

    public List<ProfileReceiveOnlyAccount> getAllReceiveOnlyBankAccountMappingsForProfile(Long profileId) {
        return profileReceiveOnlyAccountRepository.findAllByProfileIdOrderById(profileId);
    }

    public ProfileReceiveOnlyAccount deactivateReceiveOnlyBankAccountMappingForProfile(Long profileId, Long recipientId) {
        var response = profileReceiveOnlyAccountRepository
            .findByProfileIdAndRecipientId(profileId, recipientId)
            .map(profileReceiveOnlyAccount -> {
                profileReceiveOnlyAccount.setActive(false);
                return profileReceiveOnlyAccountRepository.save(profileReceiveOnlyAccount);
            }).orElseThrow(() ->
                new IllegalArgumentException("No receive only account found for profileId: " + profileId + " and recipientId: " + recipientId)
            );

        // Duplicate active mappings can exist, and NO_DATA would wrongly clear the evidence of the one that stays active.
        // Evidence is per currency, so only a mapping in the same currency keeps it.
        if (profileReceiveOnlyAccountRepository.existsByProfileIdAndCcyAndActiveIsTrue(profileId, response.getCcy())) {
            log.info("Not publishing NO_DATA evidence for profileId: {} as it still has an active {} receive only account", profileId, response.getCcy());
            return response;
        }

        var account = accountDetailsClient.getAccount(response.getRecipientId());
        var handler = getHandler(SiteCurrency.valueOf(response.getCcy()), account.getType());
        handler.postDeactivateAccount(profileId);

        return response;
    }

    private ProfileReceiveOnlyAccount saveProfileAccountDetailsMapping(Long profileId, Account account) {
        ProfileReceiveOnlyAccount profileReceiveOnlyAccount = ProfileReceiveOnlyAccount.builder()
            .profileId(profileId)
            .recipientId(account.getId())
            .active(true)
            .ccy(account.getCurrency())
            .build();

        try {
            return profileReceiveOnlyAccountRepository.save(profileReceiveOnlyAccount);
        } catch (DuplicateKeyException | DbActionExecutionException ex) {
            // Spring Boot 4: DuplicateKeyException thrown directly (DbActionExecutionException removed in spring-data-relational#1956)
            // Spring Boot 3: DuplicateKeyException wrapped in DbActionExecutionException
            boolean isDuplicateKey = ex instanceof DuplicateKeyException || ex.getCause() instanceof DuplicateKeyException;

            if (!isDuplicateKey) {
                throw ex;
            }

            var response = profileReceiveOnlyAccountRepository.findByProfileIdAndRecipientId(profileId, account.getId()).orElseThrow();
            response.setActive(true);
            return profileReceiveOnlyAccountRepository.save(response);
        }
    }

    private ReceiveOnlyAccountDetailsHandler getHandler(SiteCurrency currency, String accountDetailsType) {
        return receiveOnlyAccountDetailsHandlerList.stream()
            .filter(handler -> handler.canHandle(currency, accountDetailsType))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Cannot handle currency: " + currency + " and accountDetailsType: " + accountDetailsType));
    }

}
