package pe.imperiogym.repository;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import pe.imperiogym.model.Membership;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {
    Optional<Membership> findByMemberId(UUID memberId);
}
