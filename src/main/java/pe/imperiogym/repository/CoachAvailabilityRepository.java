package pe.imperiogym.repository;

import java.time.LocalDate;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.imperiogym.model.CoachAvailability;

public interface CoachAvailabilityRepository extends JpaRepository<CoachAvailability, UUID> {
    List<CoachAvailability> findByCoachIdOrderByDateAscHoraInicioAsc(UUID id);
    List<CoachAvailability> findByCoachIdAndDate(UUID id, LocalDate date);
}
