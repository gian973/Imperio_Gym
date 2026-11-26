package pe.imperiogym.repository;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import pe.imperiogym.model.ClassSchedule;

public interface ClassScheduleRepository extends JpaRepository<ClassSchedule, UUID> {
    List<ClassSchedule> findAllByOrderByDateAscHoraInicioAsc();
    List<ClassSchedule> findByCoachIdAndCancelledFalseOrderByDateAscHoraInicioAsc(UUID coachId);
    List<ClassSchedule> findByDateAndCancelledFalse(java.time.LocalDate date);
}
