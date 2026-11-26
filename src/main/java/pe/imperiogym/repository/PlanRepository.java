package pe.imperiogym.repository;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import pe.imperiogym.model.Plan;

public interface PlanRepository extends JpaRepository<Plan, String> {
    List<Plan> findAllByOrderByMonthsAsc();
}
