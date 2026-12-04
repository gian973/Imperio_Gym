package pe.imperiogym.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;

@Entity
@Table(name = "payment_orders")
public class PaymentOrder {

    @Id
    public UUID id;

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

    @Column(name = "provider_id", unique = true)
    public String providerId;

    @Column(name = "checkout_url", length = 1000)
    public String checkoutUrl;

    public String status = "CREADA";

    @Column(name = "payment_method")
    public String paymentMethod;

    public String getPaymentMethodLabel() {
        return switch (paymentMethod == null ? "" : paymentMethod) {
            case "yape" -> "Yape";
            case "plin" -> "Plin";
            case "credit" -> "Tarjeta de crédito";
            case "debit" -> "Tarjeta de débito";
            default -> "Mercado Pago";
        };
    }

    @Column(name = "created_at")
    public Instant createdAt;

    @Column(name = "paid_at")
    public Instant paidAt;

    @Column(name = "membership_start")
    public LocalDate membershipStart;

    @Column(name = "membership_end")
    public LocalDate membershipEnd;
}
