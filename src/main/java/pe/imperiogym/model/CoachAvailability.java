package pe.imperiogym.model;

import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity
@Table(name = "coach_availability")
public class CoachAvailability {

    @Id
    public UUID id = UUID.randomUUID();

    @ManyToOne(optional = false)
    @JoinColumn(name = "coach_id")
    public Member coach;

    @Column(name = "available_date")
    public LocalDate date;

    @Column(name = "starts_at")
    public LocalTime horaInicio;

    @Column(name = "ends_at")
    public LocalTime horaFin;
}
