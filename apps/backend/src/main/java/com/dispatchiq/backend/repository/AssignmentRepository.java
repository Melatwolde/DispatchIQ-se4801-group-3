package com.dispatchiq.backend.repository;

import com.dispatchiq.backend.entity.Assignment;
import com.dispatchiq.backend.entity.AssignmentStatus;
import com.dispatchiq.backend.entity.DeliveryStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Assignment a WHERE a.id = :id")
    Optional<Assignment> findByIdForUpdate(@Param("id") UUID id);

    long countByDriverIdAndStatusIn(UUID driverId, Collection<AssignmentStatus> statuses);

    Optional<Assignment> findByIdAndDriverId(UUID id, UUID driverId);

    Optional<Assignment> findFirstByDriverIdAndStatusInOrderByCreatedAtDesc(UUID driverId, List<AssignmentStatus> statuses);

    List<Assignment> findByDeliveryIdAndStatusIn(UUID deliveryId, List<AssignmentStatus> statuses);

    List<Assignment> findByDriverIdAndStatusInOrderByCreatedAtDesc(UUID driverId, List<AssignmentStatus> statuses);

    List<Assignment> findByStatusOrderByCreatedAtDesc(AssignmentStatus status);
    
    List<Assignment> findByStatusInOrderByCreatedAtDesc(List<AssignmentStatus> statuses);

    @Query("SELECT a FROM Assignment a WHERE a.delivery.status = :status ORDER BY a.createdAt DESC")
    List<Assignment> findByDeliveryStatusOrderByCreatedAtDesc(@Param("status") DeliveryStatus status);
}