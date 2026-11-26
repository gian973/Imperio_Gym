package pe.imperiogym.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import pe.imperiogym.repository.OperationLockRepository;

@Service
public class OperationGuard {

    private final OperationLockRepository locks;

    public OperationGuard(OperationLockRepository locks) {
        this.locks = locks;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock() {
        locks.lockOperations();
    }
}
