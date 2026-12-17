package com.pharmashiled.pharmashiled.security;

import com.pharmashiled.pharmashiled.entity.AppUser;
import com.pharmashiled.pharmashiled.repository.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

public class CurrentRoleRefreshFilter extends OncePerRequestFilter {

    private final AppUserRepository appUserRepository;

    public CurrentRoleRefreshFilter(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AppUserDetails details) {
            Optional<AppUser> currentUser = appUserRepository.findById(details.getUser().getId());
            if (currentUser.isEmpty()) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                response.setContentType(MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8");
                response.getWriter().write("{\"message\":\"Your account is no longer available. Please sign in again.\"}");
                return;
            }

            AppUserDetails refreshedDetails = new AppUserDetails(currentUser.get());
            UsernamePasswordAuthenticationToken refreshedAuthentication =
                    new UsernamePasswordAuthenticationToken(
                            refreshedDetails,
                            authentication.getCredentials(),
                            refreshedDetails.getAuthorities()
                    );
            refreshedAuthentication.setDetails(authentication.getDetails());
            SecurityContextHolder.getContext().setAuthentication(refreshedAuthentication);
        }
        filterChain.doFilter(request, response);
    }
}
