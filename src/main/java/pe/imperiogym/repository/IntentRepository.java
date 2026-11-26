package pe.imperiogym.repository;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import pe.imperiogym.model.PurchaseIntent;

public interface IntentRepository extends JpaRepository<PurchaseIntent, UUID> {
    List<PurchaseIntent> findByMemberIdOrderByCreatedAtDesc(UUID memberId);
    Optional<PurchaseIntent> findByMemberIdAndPlanIdAndKindAndStatus(
        UUID memberId,
        String planId,
        String kind,
        String status
    );
}
