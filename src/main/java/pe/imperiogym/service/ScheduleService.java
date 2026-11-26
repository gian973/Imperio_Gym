package pe.imperiogym.service;

import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.dto.Forms;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;

@Service
public class ScheduleService {

    private final ClassScheduleRepository schedules;
    private final CoachAvailabilityRepository availability;
    private final ClassBookingRepository bookings;
    private final CoachService coaches;
    private final PortalService portal;
    private final OperationGuard guard;

    public ScheduleService(
        ClassScheduleRepository schedules,
        CoachAvailabilityRepository availability,
        ClassBookingRepository bookings,
        CoachService coaches,
        PortalService portal,
        OperationGuard guard
    ) {
        this.schedules = schedules;
        this.availability = availability;
        this.bookings = bookings;
        this.coaches = coaches;
        this.portal = portal;
        this.guard = guard;
    }

    public ClassSchedule get(UUID id) {
        return schedules
            .findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public ClassSchedule manageable(String email, UUID id) {
        ClassSchedule s = get(id);
        Member actor = coaches.actor(email);
        if (
            !actor.role.equals("ADMIN") && (s.coach == null || !actor.id.equals(s.coach.id))
        ) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return s;
    }

    public List<ClassSchedule> listSchedules(String email) {
        Member actor = coaches.actor(email);
        return actor.role.equals("ADMIN")
            ? schedules.findAllByOrderByDateAscHoraInicioAsc()
            : schedules.findByCoachIdAndCancelledFalseOrderByDateAscHoraInicioAsc(actor.id);
    }

    private String room(String value) {
        return value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public boolean future(ClassSchedule s) {
        return LocalDateTime.of(s.date, s.horaInicio).isAfter(LocalDateTime.now(portal.clock()));
    }

    public long reserved(UUID id) {
        return bookings.countByScheduleIdAndStatus(id, "CONFIRMADA");
    }

    public List<ClassBooking> roster(String actor, UUID id) {
        manageable(actor, id);
        return bookings.findByScheduleIdAndStatus(id, "CONFIRMADA");
    }

    @Transactional
    public ClassSchedule create(String email, Forms.Schedule form) {
        return save(email, null, form);
    }

    @Transactional
    public ClassSchedule update(String email, UUID id, Forms.Schedule form) {
        return save(email, id, form);
    }

    private ClassSchedule save(String email, UUID id, Forms.Schedule form) {
        guard.lock();
        Member actor = coaches.actor(email);
        ClassSchedule s = id == null ? new ClassSchedule() : manageable(email, id);
        if (s.cancelled) throw new IllegalArgumentException(
            "Una clase cancelada no puede editarse."
        );
        coaches.authorize(email, form.coachId());
        Member coach = coaches.coach(form.coachId());
        if (!coach.enabled) throw new IllegalArgumentException("Selecciona un coach activo.");
        if (
            !form.horaFin().isAfter(form.horaInicio()) ||
            !LocalDateTime.of(form.date(), form.horaInicio()).isAfter(
                LocalDateTime.now(portal.clock())
            )
        ) throw new IllegalArgumentException(
            "La clase debe comenzar en el futuro y finalizar despu\u00e9s de su inicio."
        );
        if (
            form.cupoMaximo() <= 0 || form.cupoMaximo() < reserved(s.id)
        ) throw new IllegalArgumentException(
            "El cupo debe ser positivo y no puede ser menor que las reservas confirmadas."
        );
        if (
            id != null &&
            reserved(id) > 0 &&
            (!s.date.equals(form.date()) ||
                !s.horaInicio.equals(form.horaInicio()) ||
                !s.horaFin.equals(form.horaFin()) ||
                s.coach == null ||
                !s.coach.id.equals(coach.id) ||
                !room(s.room).equals(room(form.room())))
        ) throw new IllegalArgumentException(
            "Hay clientes con reserva. Cancela esta clase antes de cambiar su coach, fecha, horas o sala."
        );
        if (
            availability
                .findByCoachIdAndDate(coach.id, form.date())
                .stream()
                .noneMatch(
                    a ->
                        !a.horaInicio.isAfter(form.horaInicio()) &&
                        !a.horaFin.isBefore(form.horaFin())
                )
        ) throw new IllegalArgumentException(
            "El coach no tiene disponibilidad para todo ese horario."
        );
        for (ClassSchedule other : schedules.findByDateAndCancelledFalse(form.date())) {
            if (
                !other.id.equals(s.id) &&
                other.horaInicio.isBefore(form.horaFin()) &&
                other.horaFin.isAfter(form.horaInicio()) &&
                ((other.coach != null && other.coach.id.equals(coach.id)) ||
                    room(other.room).equals(room(form.room())))
            ) throw new IllegalArgumentException(
                "El horario se cruza con una clase del mismo coach o de la misma sala."
            );
        }
        if (id == null) s.createdBy = actor;
        s.name = form.name().trim();
        s.date = form.date();
        s.horaInicio = form.horaInicio();
        s.horaFin = form.horaFin();
        s.cupoMaximo = form.cupoMaximo();
        s.coach = coach;
        s.room = form.room().trim().replaceAll("\\s+", " ");
        return schedules.saveAndFlush(s);
    }

    @Transactional
    public void cancel(String actor, UUID id) {
        guard.lock();
        ClassSchedule s = manageable(actor, id);
        if (!future(s)) throw new IllegalArgumentException(
            "La clase ya comenz\u00f3; no se puede cancelar desde este panel."
        );
        s.cancelled = true;
        bookings.findByScheduleIdAndStatus(id, "CONFIRMADA").forEach(b -> b.status = "CANCELADA");
    }
}
