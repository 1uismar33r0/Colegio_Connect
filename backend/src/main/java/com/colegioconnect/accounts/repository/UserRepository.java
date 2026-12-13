package com.colegioconnect.accounts.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.colegioconnect.accounts.entity.User;
import com.colegioconnect.accounts.entity.AccountType;
import com.colegioconnect.accounts.entity.UserStatus;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("select u from User u where locate(:term, lower(u.email)) > 0")
    Page<User> searchDirectory(@Param("term") String term, Pageable pageable);

    boolean existsByEmail(String email);

    boolean existsByIdAndStatusAndAccountTypeAndEmailVerifiedTrue(UUID id, UserStatus status, AccountType type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> lockByEmail(@Param("email") String email);

    Optional<User> findByEmail(String email);

    @Query("select u from User u where lower(u.email) = :email")
    Page<User> findByNormalizedEmail(@Param("email") String email, Pageable pageable);
}
