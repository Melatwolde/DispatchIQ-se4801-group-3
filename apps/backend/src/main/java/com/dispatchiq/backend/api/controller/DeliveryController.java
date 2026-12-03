package com.dispatchiq.backend.api.controller;

import com.dispatchiq.backend.api.dto.DeliveryDto;
import com.dispatchiq.backend.api.dto.request.DeliveryRequestDTO;
import com.dispatchiq.backend.entity.DeliveryStatus;
import com.dispatchiq.backend.repository.UserRepository;
import com.dispatchiq.backend.service.DeliveryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import com.dispatchiq.backend.entity.User;

import java.util.UUID;

@RestController
@RequestMapping("/api/deliveries")
@CrossOrigin(origins = {"http://localhost:3000", "http://127.0.0.1:3000"})
@Validated
@Tag(name = "deliveries", description = "Delivery CRUD, tracking, and lifecycle management")
public class DeliveryController {

    private final DeliveryService deliveryService;
    private final UserRepository userRepository;

    public DeliveryController(DeliveryService deliveryService, UserRepository userRepository) {
        this.deliveryService = deliveryService;
        this.userRepository = userRepository;
    }
    private UUID extractUserId(Authentication authentication) {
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

        // Support tokens whose 'sub' is already a UUID as well as email-based 'sub' claims
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ignored) {
            return userRepository.findByEmailIgnoreCase(subject)
                    .map(User::getId)
                    .orElseThrow(() -> new IllegalStateException("User not found for " + subject));
        }
    }

    public record UpdateStatusRequest(@NotNull DeliveryStatus status) {}

    @PostMapping
    public ResponseEntity<DeliveryDto> create(
            @Valid @RequestBody DeliveryRequestDTO request,
            Authentication authentication
    ) {
        UUID actorId = extractUserId(authentication);
        DeliveryDto created = deliveryService.createFromRequest(request, actorId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    // Track user's deliveries (or all deliveries for dispatcher/admin), optionally filtered by status
    // Example: GET /api/deliveries?status=DELIVERED&page=0&size=20
    @GetMapping
    public ResponseEntity<Page<DeliveryDto>> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @RequestParam(required = false) DeliveryStatus status,
            Authentication authentication
    ) {
        UUID actorId = extractUserId(authentication);
        String role = extractPrimaryRole(authentication);
        Page<DeliveryDto> page = deliveryService.listDeliveries(actorId, role, status, pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/available")
    public ResponseEntity<Page<DeliveryDto>> getAvailableDeliveries(
            @PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<DeliveryDto> page = deliveryService.getAvailableDeliveries(pageable);
        return ResponseEntity.ok(page);
    }

    @GetMapping("/{id}")
    public ResponseEntity<DeliveryDto> getById(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        UUID actorId = extractUserId(authentication);
        String role = extractPrimaryRole(authentication);
        return ResponseEntity.ok(deliveryService.getById(id, actorId, role));
    }

    @PutMapping("/{id}")
    public ResponseEntity<DeliveryDto> update(
            @PathVariable UUID id,
            @Valid @RequestBody DeliveryRequestDTO request,
            Authentication authentication
    ) {
        UUID actorId = extractUserId(authentication);
        String role = extractPrimaryRole(authentication);
        return ResponseEntity.ok(deliveryService.updateDelivery(id, request, actorId, role));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<DeliveryDto> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateStatusRequest body,
            Authentication authentication
    ) {
        UUID actorId = extractUserId(authentication);
        String role = extractPrimaryRole(authentication);
        return ResponseEntity.ok(deliveryService.updateStatus(id, body.status(), actorId, role));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<DeliveryDto> cancel(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        UUID actorId = extractUserId(authentication);
        String role = extractPrimaryRole(authentication);
        return ResponseEntity.ok(deliveryService.cancelDelivery(id, actorId, role));
    }

    // private UUID extractUserId(Authentication authentication) {
    //     if (authentication == null || authentication.getName() == null) {
    //         throw new IllegalStateException("Authenticated user principal is missing");
    //     }
    //     return UUID.fromString(authentication.getName());
    // }

    private String extractPrimaryRole(Authentication authentication) {
        if (authentication == null) {
            return "user";
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(auth -> auth.replaceFirst("^ROLE_", "").toLowerCase())
                .findFirst()
                .orElse("user");
    }
}