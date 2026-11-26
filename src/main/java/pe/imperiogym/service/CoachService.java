package pe.imperiogym.service;

import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.dto.AdminForms;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;

@Service
public class CoachService {

    private final MemberRepository members;
    private final CoachAvailabilityRepository availability;
    private final ClassScheduleRepository schedules;
    private final PasswordEncoder passwords;
    private final OperationGuard guard;
    private final PortalService portal;

    public CoachService(
        MemberRepository members,
        CoachAvailabilityRepository availability,
        ClassScheduleRepository schedules,
        PasswordEncoder passwords,
        OperationGuard guard,
        PortalService portal
    ) {
        this.members = members;
        this.availability = availability;
        this.schedules = schedules;
        this.passwords = passwords;
        this.guard = guard;
        this.portal = portal;
    }

    public List<Member> coaches() {
        return members.findByRoleAndDeletedFalseOrderByNameAsc("COACH");
    }

    public List<Member> activeCoaches() {
        return members.findByRoleAndDeletedFalseAndEnabledTrueOrderByNameAsc("COACH");
    }

    public Member coach(UUID id) {
        return members
            .findById(id)
            .filter(m -> m.role.equals("COACH") && !m.deleted)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Member actor(String email) {
        Member actor = portal.member(email);
        if (
            !actor.enabled || actor.deleted || !Set.of("ADMIN", "COACH").contains(actor.role)
        ) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return actor;
    }

    public void authorize(String email, UUID coachId) {
        Member actor = actor(email);
        if (
            !actor.role.equals("ADMIN") && !actor.id.equals(coachId)
        ) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private void admin(String email) {
        if (!actor(email).role.equals("ADMIN")) throw new ResponseStatusException(
            HttpStatus.FORBIDDEN
        );
    }

    private String email(String email, UUID exclude) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (
            members
                .findByEmail(normalized)
                .filter(m -> !m.id.equals(exclude))
                .isPresent()
        ) throw new IllegalArgumentException("Ese correo ya pertenece a otra cuenta.");
        return normalized;
    }

    @Transactional
    public Member create(String actor, AdminForms.CoachCreate form) {
        guard.lock();
        admin(actor);
        if (
            !Objects.equals(form.password(), form.confirmPassword())
        ) throw new IllegalArgumentException("Las contraseñas no coinciden.");
        Member coach = new Member(
            form.name().trim(),
            email(form.email(), null),
            passwords.encode(form.password())
        );
        coach.role = "COACH";
        coach.phone = form.phone().trim();
        coach.specialty = form.specialty().trim();
        return members.saveAndFlush(coach);
    }

    @Transactional
    public void update(String actor, UUID id, AdminForms.CoachEdit form) {
        guard.lock();
        admin(actor);
        Member coach = coach(id);
        if (!form.enabled() && hasFutureClasses(id)) throw new IllegalArgumentException(
            "Reasigna o cancela las clases futuras antes de desactivar al coach."
        );
        coach.name = form.name().trim();
        coach.email = email(form.email(), id);
        coach.phone = form.phone().trim();
        coach.specialty = form.specialty().trim();
        coach.enabled = form.enabled();
    }

    @Transactional
    public void delete(String actor, UUID id) {
        guard.lock();
        admin(actor);
        Member coach = coach(id);
        if (hasFutureClasses(id)) throw new IllegalArgumentException(
            "Reasigna o cancela las clases futuras antes de eliminar al coach."
        );
        coach.enabled = false;
        coach.deleted = true;
    }

    private boolean hasFutureClasses(UUID id) {
        return schedules
            .findByCoachIdAndCancelledFalseOrderByDateAscHoraInicioAsc(id)
            .stream()
            .anyMatch(s ->
                LocalDateTime.of(s.date, s.horaFin).isAfter(LocalDateTime.now(portal.clock()))
            );
    }

    public List<CoachAvailability> availability(String actor, UUID id) {
        authorize(actor, id);
        coach(id);
        return availability.findByCoachIdOrderByDateAscHoraInicioAsc(id);
    }

    @Transactional
    public void addAvailability(String actor, UUID id, AdminForms.Availability form) {
        guard.lock();
        authorize(actor, id);
        Member coach = coach(id);
        if (
            form.date().isBefore(portal.today()) || !form.horaFin().isAfter(form.horaInicio())
        ) throw new IllegalArgumentException(
            "Usa una fecha desde hoy y una hora de fin posterior al inicio."
        );
        if (
            availability
                .findByCoachIdAndDate(id, form.date())
                .stream()
                .anyMatch(
                    a ->
                        a.horaInicio.isBefore(form.horaFin()) &&
                        a.horaFin.isAfter(form.horaInicio())
                )
        ) throw new IllegalArgumentException(
            "Ese bloque de disponibilidad se cruza con otro existente."
        );
        CoachAvailability block = new CoachAvailability();
        block.coach = coach;
        block.date = form.date();
        block.horaInicio = form.horaInicio();
        block.horaFin = form.horaFin();
        availability.save(block);
    }

    @Transactional
    public void removeAvailability(String actor, UUID id, UUID blockId) {
        guard.lock();
        authorize(actor, id);
        CoachAvailability block = availability
            .findById(blockId)
            .filter(a -> a.coach.id.equals(id))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        boolean required = schedules
            .findByCoachIdAndCancelledFalseOrderByDateAscHoraInicioAsc(id)
            .stream()
            .filter(
                s ->
                    s.date.equals(block.date) &&
                    LocalDateTime.of(s.date, s.horaFin).isAfter(LocalDateTime.now(portal.clock()))
            )
            .anyMatch(s ->
                availability
                    .findByCoachIdAndDate(id, s.date)
                    .stream()
                    .noneMatch(
                        a ->
                            !a.id.equals(blockId) &&
                            !a.horaInicio.isAfter(s.horaInicio) &&
                            !a.horaFin.isBefore(s.horaFin)
                    )
            );
        if (required) throw new IllegalArgumentException(
            "Este bloque tiene clases asignadas. Cambia o cancela esas clases antes de eliminarlo."
        );
        availability.delete(block);
    }
}
