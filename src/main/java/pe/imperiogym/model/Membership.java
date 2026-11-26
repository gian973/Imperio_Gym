package pe.imperiogym.model;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "memberships")
public class Membership {

    @Id
    public UUID id = UUID.randomUUID();

    @OneToOne(optional = false)
    @JoinColumn(name = "member_id", unique = true)
    public Member member;

    @ManyToOne(optional = false)
    @JoinColumn(name = "plan_id")
    public Plan plan;

    @Column(name = "starts_on")
    public LocalDate startsOn;

    @Column(name = "ends_on")
    public LocalDate endsOn;

    public String status = "ACTIVA";

    public boolean activeOn(LocalDate day) {
        return status.equals("ACTIVA") && !startsOn.isAfter(day) && !endsOn.isBefore(day);
    }
}
