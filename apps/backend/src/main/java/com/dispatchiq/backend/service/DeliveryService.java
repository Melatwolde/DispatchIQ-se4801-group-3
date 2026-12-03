package com.dispatchiq.backend.service;

import com.dispatchiq.backend.api.dto.DeliveryDto;
import com.dispatchiq.backend.api.dto.request.DeliveryRequestDTO;
import com.dispatchiq.backend.entity.DeliveryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface DeliveryService {

    DeliveryDto create(DeliveryDto dto);

    DeliveryDto createFromRequest(DeliveryRequestDTO request, UUID actorId);

    Page<DeliveryDto> listDeliveries(UUID actorId, String role, DeliveryStatus status, Pageable pageable);

    Page<DeliveryDto> getAvailableDeliveries(Pageable pageable);

    DeliveryDto getById(UUID id, UUID actorId, String role);

    DeliveryDto updateDelivery(UUID id, DeliveryRequestDTO request, UUID actorId, String role);

    DeliveryDto updateStatus(UUID id, DeliveryStatus nextStatus, UUID actorId, String role);

    DeliveryDto cancelDelivery(UUID id, UUID actorId, String role);

    DeliveryDto reject(UUID id, UUID actorId, String role);
}