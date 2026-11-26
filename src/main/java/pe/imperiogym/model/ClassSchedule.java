package pe.imperiogym.model;

import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;

@Entity
@Table(name = "class_schedules")
public class ClassSchedule {

    @Id
    public UUID id = UUID.randomUUID();

    @Column(nullable = false)
    public String name;

    @Column(name = "class_date", nullable = false)
    public LocalDate date;

    @Column(name = "starts_at", nullable = false)
    public LocalTime horaInicio;

    @Column(name = "ends_at", nullable = false)
    public LocalTime horaFin;

    @Column(name = "capacity", nullable = false)
    public Integer cupoMaximo;

    @ManyToOne(optional = false)
    @JoinColumn(name = "created_by")
    public Member createdBy;

    @ManyToOne
    @JoinColumn(name = "coach_id")
    public Member coach;

    public String room = "Sala principal";
    public boolean cancelled;
}
