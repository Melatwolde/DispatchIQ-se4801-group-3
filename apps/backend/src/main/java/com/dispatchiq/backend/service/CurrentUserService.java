package com.dispatchiq.backend.service;

import com.dispatchiq.backend.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class CurrentUserService {

    private final UserRepository users;

    public CurrentUserService(UserRepository users) {
        this.users = users;
    }

    public UUID id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authenticated user principal is missing");
        }

        Object principal = authentication.getPrincipal();
        String subject = principal instanceof UserDetails userDetails
                ? userDetails.getUsername()
                : authentication.getName();
        if (subject == null || subject.isBlank()) {
            throw new IllegalStateException("Authenticated user subject is missing");
        }

        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ignored) {
            return users.findByEmailIgnoreCase(subject)
                    .map(user -> user.getId())
                    .orElseThrow(() -> new UsernameNotFoundException("Authenticated user not found"));
        }
    }
}
