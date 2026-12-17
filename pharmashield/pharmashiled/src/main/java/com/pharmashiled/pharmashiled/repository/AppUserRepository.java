package com.pharmashiled.pharmashiled.repository;

import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.enums.AppRole;
import com.pharmashiled.pharmashiled.enums.AccountStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, String> {

    Optional<AppUser> findByEmailIgnoreCase(String email);

    Optional<AppUser> findByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    long countByRole(AppRole role);

    Optional<AppUser> findFirstByRoleAndAccountStatus(AppRole role, AccountStatus accountStatus);
}
