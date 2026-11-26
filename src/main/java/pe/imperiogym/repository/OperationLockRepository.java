package pe.imperiogym.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import pe.imperiogym.model.OperationLock;

public interface OperationLockRepository extends JpaRepository<OperationLock, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from OperationLock l where l.id=1")
    OperationLock lockOperations();
}
