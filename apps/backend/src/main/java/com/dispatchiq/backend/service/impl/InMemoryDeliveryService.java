package com.dispatchiq.backend.service.impl;

import com.dispatchiq.backend.api.dto.AssignmentRequest;
import com.dispatchiq.backend.api.dto.DeliveryDto;
import com.dispatchiq.backend.api.dto.request.DeliveryRequestDTO;
import com.dispatchiq.backend.api.exception.AssignmentValidationException;
import com.dispatchiq.backend.api.mapper.DeliveryMapper;
import com.dispatchiq.backend.entity.Delivery;
import com.dispatchiq.backend.entity.DeliveryStatus;
import com.dispatchiq.backend.entity.User;
import com.dispatchiq.backend.repository.DeliveryRepository;
import com.dispatchiq.backend.repository.UserRepository;
import com.dispatchiq.backend.service.AssignmentService;
import com.dispatchiq.backend.service.DeliveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class InMemoryDeliveryService implements DeliveryService {

    private static final Logger log = LoggerFactory.getLogger(InMemoryDeliveryService.class);

    private final DeliveryRepository deliveryRepository;
    private final UserRepository userRepository;
    private final AssignmentService assignmentService;

    public InMemoryDeliveryService(
            DeliveryRepository deliveryRepository,
            UserRepository userRepository,
            AssignmentService assignmentService
    ) {
        this.deliveryRepository = deliveryRepository;
        this.userRepository = userRepository;
        this.assignmentService = assignmentService;
    }

    @Override
    @Transactional
    public DeliveryDto create(DeliveryDto dto) {
        User currentUser = resolveCurrentUser();
        UUID deliveryId = UUID.randomUUID();
        log.debug("Creating delivery {} for user {}", deliveryId, currentUser.getId());

        deliveryRepository.saveDeliveryWithCoords(
                deliveryId,
                currentUser.getId(),
                dto.pickupAddress(),
                dto.pickupLongitude(),
                dto.pickupLatitude(),
                dto.dropoffAddress(),
                dto.dropoffLongitude(),
                dto.dropoffLatitude(),
                dto.requestedPickupTime() != null ? dto.requestedPickupTime().toOffsetDateTime() : null,
                dto.deadline() != null ? dto.deadline().toOffsetDateTime() : null,
                dto.priority() != null ? dto.priority().name() : "MEDIUM",
                dto.status() != null ? dto.status().name() : "PENDING",
                dto.specialInstructions()
        );

        return DeliveryMapper.withId(deliveryId.toString(), dto);
    }

    @Override
    @Transactional
    public DeliveryDto createFromRequest(DeliveryRequestDTO request, UUID actorId) {
        User customer = resolveUserByIdOrContext(actorId);
        if (request.status() != null && request.status() != DeliveryStatus.PENDING) {
            throw new AssignmentValidationException("New deliveries must start as PENDING");
        }
        DeliveryStatus status = DeliveryStatus.PENDING;
        UUID deliveryId = UUID.randomUUID();

        log.info("Creating delivery {} for customer {} with status {}", deliveryId, customer.getId(), status);

        deliveryRepository.saveDeliveryWithCoords(
                deliveryId,
                customer.getId(),
                request.pickupAddress(),
                request.pickupLongitude(),
                request.pickupLatitude(),
                request.dropoffAddress(),
                request.dropoffLongitude(),
                request.dropoffLatitude(),
                null,
                null,
                request.urgency().toPriority().name(),
                status.name(),
                request.notes() != null ? request.notes() : ""
        );

        try {
            AssignmentRequest assignmentReq = new AssignmentRequest(
                    deliveryId.toString(),
                    null,
                    request.urgency().toPriority().ordinal() + 1,
                    "Auto-assigned for dispatcher approval"
            );
            assignmentService.assign(assignmentReq);
            log.debug("Auto-created assignment for delivery {}", deliveryId);
        } catch (Exception ex) {
            log.warn("Failed to auto-create assignment for delivery {}: {}", deliveryId, ex.getMessage());
        }

        return new DeliveryDto(
                deliveryId.toString(),
                status,
                request.pickupAddress(),
                request.pickupLatitude(),
                request.pickupLongitude(),
                request.dropoffAddress(),
                request.dropoffLatitude(),
                request.dropoffLongitude(),
                null,
                null,
                request.urgency().toPriority(),
                request.notes()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DeliveryDto> listDeliveries(UUID actorId, String role, DeliveryStatus status, Pageable pageable) {
        Page<Delivery> entities;

        if (isPrivilegedRole(role)) {
            entities = status != null
                    ? deliveryRepository.findByStatus(status, pageable)
                    : deliveryRepository.findAll(pageable);
        } else {
            entities = status != null
                    ? deliveryRepository.findByCustomerIdAndStatus(actorId, status, pageable)
                    : deliveryRepository.findByCustomerId(actorId, pageable);
        }

        List<DeliveryDto> dtos = entities.stream()
                .map(this::setCoords)
                .map(DeliveryMapper::toDto)
                .toList();

        return new PageImpl<>(dtos, pageable, entities.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DeliveryDto> getAvailableDeliveries(Pageable pageable) {
        Page<Delivery> entities = deliveryRepository.findUnassignedPending(pageable);

        List<DeliveryDto> dtos = entities.stream()
                .map(this::setCoords)
                .map(DeliveryMapper::toDto)
                .toList();

        return new PageImpl<>(dtos, pageable, entities.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public DeliveryDto getById(UUID id, UUID actorId, String role) {
        Delivery delivery = findAuthorizedDelivery(id, actorId, role);
        return DeliveryMapper.toDto(setCoords(delivery));
    }

    @Override
    @Transactional
    public DeliveryDto updateDelivery(UUID id, DeliveryRequestDTO request, UUID actorId, String role) {
        Delivery existing = findAuthorizedDelivery(id, actorId, role);
        if (request.status() != null && request.status() != existing.getStatus()) {
            throw new AssignmentValidationException("Delivery status must be changed through the status endpoint");
        }
        DeliveryStatus targetStatus = existing.getStatus();

        String pickupWkt = formatWktPoint(request.pickupLongitude(), request.pickupLatitude());
        String dropoffWkt = formatWktPoint(request.dropoffLongitude(), request.dropoffLatitude());

        UUID customerId = existing.getCustomer() != null
        ? existing.getCustomer().getId()
        : actorId;

        deliveryRepository.updateDeliveryWithCoords(
                id,
                customerId,
                request.pickupAddress(),
                pickupWkt,
                request.dropoffAddress(),
                dropoffWkt,
                existing.getDeadline(),
                request.urgency().toPriority().name(),
                targetStatus.name(),
                request.notes() != null ? request.notes() : ""
        );

        return getById(id, actorId, role);
    }

    @Override
    @Transactional
    public DeliveryDto updateStatus(UUID id, DeliveryStatus nextStatus, UUID actorId, String role) {
        Delivery existing = findAuthorizedDelivery(id, actorId, role);

        if (!isPrivilegedRole(role) && nextStatus != DeliveryStatus.CANCELLED) {
            throw new AccessDeniedException("Only dispatchers or admins can set status to " + nextStatus);
        }
        if (nextStatus == DeliveryStatus.ASSIGNED) {
            throw new AssignmentValidationException("A delivery becomes ASSIGNED when a driver accepts its assignment");
        }

        validateStatusTransition(existing.getStatus(), nextStatus);
        deliveryRepository.updateStatusById(id, nextStatus);
        return getById(id, actorId, role);
    }

    @Override
    @Transactional
    public DeliveryDto cancelDelivery(UUID id, UUID actorId, String role) {
        return updateStatus(id, DeliveryStatus.CANCELLED, actorId, role);
    }

    @Override
    @Transactional
    public DeliveryDto reject(UUID id, UUID actorId, String role) {
        return updateStatus(id, DeliveryStatus.REJECTED, actorId, role);
    }

    private Delivery findAuthorizedDelivery(UUID id, UUID actorId, String role) {
        Delivery delivery = deliveryRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Delivery not found: " + id));

        UUID ownerId = delivery.getCustomer() != null ? delivery.getCustomer().getId() : null;
    if (!isPrivilegedRole(role) && !idMatches(ownerId, actorId)) {
        throw new AccessDeniedException("You do not have access to delivery: " + id);
    }
        return delivery;
    }

    private void validateStatusTransition(DeliveryStatus current, DeliveryStatus next) {
        if (current == DeliveryStatus.DELIVERED || current == DeliveryStatus.CANCELLED) {
            throw new IllegalStateException("Cannot transition delivery from terminal status " + current);
        }
        if (current == next) {
            return;
        }
    }

    private boolean isPrivilegedRole(String role) {
        return "admin".equalsIgnoreCase(role) || "dispatcher".equalsIgnoreCase(role);
    }

    private boolean idMatches(UUID ownerId, UUID actorId) {
        return ownerId != null && actorId != null && ownerId.equals(actorId);
    }

    private String formatWktPoint(Double lng, Double lat) {
        double safeLng = lng != null ? lng : 0.0;
        double safeLat = lat != null ? lat : 0.0;
        return "POINT(" + safeLng + " " + safeLat + ")";
    }

    private User resolveUserByIdOrContext(UUID actorId) {
        if (actorId != null) {
            return userRepository.findById(actorId).orElseGet(this::resolveCurrentUser);
        }
        return resolveCurrentUser();
    }

    private User resolveCurrentUser() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getPrincipal() == null) {
            throw new UsernameNotFoundException("Authenticated customer required");
        }
        Object principal = auth.getPrincipal();
        String email = principal instanceof UserDetails userDetails
                ? userDetails.getUsername()
                : principal.toString();

        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("Authenticated customer not found"));
    }

    private Delivery setCoords(Delivery d) {
        if (d != null) {
            if (d.getPickupCoords() != null && !d.getPickupCoords().isEmpty()) {
                d.setPickupLongitude(d.getPickupCoords().getX());
                d.setPickupLatitude(d.getPickupCoords().getY());
            } else {
                Double pickupLat = deliveryRepository.findPickupLatitudeById(d.getId());
                Double pickupLong = deliveryRepository.findPickupLongitudeById(d.getId());
                d.setPickupLatitude(pickupLat != null ? pickupLat : 0.0);
                d.setPickupLongitude(pickupLong != null ? pickupLong : 0.0);
            }

            if (d.getDropoffCoords() != null && !d.getDropoffCoords().isEmpty()) {
                d.setDropoffLongitude(d.getDropoffCoords().getX());
                d.setDropoffLatitude(d.getDropoffCoords().getY());
            } else {
                Double dropoffLat = deliveryRepository.findDropoffLatitudeById(d.getId());
                Double dropoffLong = deliveryRepository.findDropoffLongitudeById(d.getId());
                d.setDropoffLatitude(dropoffLat != null ? dropoffLat : 0.0);
                d.setDropoffLongitude(dropoffLong != null ? dropoffLong : 0.0);
            }
        }
        return d;
    }
}