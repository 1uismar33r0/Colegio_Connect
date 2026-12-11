package com.colegioconnect.accounts.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.UserStatus;

public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByEmail(String email);

    boolean existsByIdAndStatusAndAccountTypeAndEmailVerifiedTrue(UUID id, UserStatus status, AccountType type);

    Optional<User> findByEmail(String email);
}
