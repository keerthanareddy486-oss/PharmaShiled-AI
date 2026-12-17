package com.pharmashiled.pharmashiled.service;

import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import com.pharmashiled.pharmashiled.security.AppUserDetails;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository appUserRepository;

    public AppUserDetailsService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String identity) throws UsernameNotFoundException {
        String normalizedIdentity = identity.trim();
        AppUser user = (normalizedIdentity.contains("@")
                ? appUserRepository.findByEmailIgnoreCase(normalizedIdentity)
                : appUserRepository.findByUsernameIgnoreCase(normalizedIdentity))
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));
        return new AppUserDetails(user);
    }
}
