package pe.imperiogym.repository;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.imperiogym.model.ClassBooking;

public interface ClassBookingRepository extends JpaRepository<ClassBooking, UUID> {
    Optional<ClassBooking> findByScheduleIdAndMemberId(UUID scheduleId, UUID memberId);
    long countByScheduleIdAndStatus(UUID id, String status);
    List<ClassBooking> findByScheduleIdAndStatus(UUID id, String status);
    List<ClassBooking> findByMemberIdOrderByCreatedAtDesc(UUID id);
}
