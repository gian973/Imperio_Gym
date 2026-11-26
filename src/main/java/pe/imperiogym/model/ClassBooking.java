package pe.imperiogym.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "class_bookings")
public class ClassBooking {

    @Id
    public UUID id = UUID.randomUUID();

    @ManyToOne(optional = false)
    @JoinColumn(name = "schedule_id")
    public ClassSchedule schedule;

    @ManyToOne(optional = false)
    @JoinColumn(name = "member_id")
    public Member member;

    public String status = "CONFIRMADA";

    @Column(name = "created_at")
    public Instant createdAt;
}
