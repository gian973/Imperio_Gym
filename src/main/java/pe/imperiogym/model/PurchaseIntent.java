package pe.imperiogym.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "purchase_intents")
public class PurchaseIntent {

    @Id
    public UUID id = UUID.randomUUID();

    @ManyToOne(optional = false)
    @JoinColumn(name = "member_id")
    public Member member;

    @ManyToOne(optional = false)
    @JoinColumn(name = "plan_id")
    public Plan plan;

    @Column(precision = 10, scale = 2)
    public BigDecimal amount;

    public int months;
    public String kind;
    public String status = "PENDIENTE_DE_PAGO";

    @Column(name = "created_at")
    public Instant createdAt;
}
