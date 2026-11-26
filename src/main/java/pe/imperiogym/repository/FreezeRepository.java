package pe.imperiogym.repository;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import pe.imperiogym.model.FreezeRequest;

public interface FreezeRepository extends JpaRepository<FreezeRequest, UUID> {
    List<FreezeRequest> findByMemberIdOrderByCreatedAtDesc(UUID memberId);
    Optional<FreezeRequest> findByIdAndMemberId(UUID id, UUID memberId);
}
