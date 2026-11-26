package pe.imperiogym.repository;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import pe.imperiogym.model.PaymentOrder;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, UUID> {
    Optional<PaymentOrder> findByProviderId(String providerId);
    List<PaymentOrder> findByMemberIdOrderByCreatedAtDesc(UUID id);
    List<PaymentOrder> findAllByOrderByCreatedAtDesc();
}
