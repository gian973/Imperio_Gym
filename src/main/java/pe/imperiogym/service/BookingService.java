package pe.imperiogym.service;

import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;

@Service
public class BookingService {

    private final ClassBookingRepository bookings;
    private final ClassScheduleRepository schedules;
    private final MembershipRepository memberships;
    private final PortalService portal;
    private final OperationGuard guard;

    public BookingService(
        ClassBookingRepository bookings,
        ClassScheduleRepository schedules,
        MembershipRepository memberships,
        PortalService portal,
        OperationGuard guard
    ) {
        this.bookings = bookings;
        this.schedules = schedules;
        this.memberships = memberships;
        this.portal = portal;
        this.guard = guard;
    }

    public record ClassCard(
        ClassSchedule schedule,
        long remaining,
        boolean booked,
        boolean eligible
    ) {}

    public List<ClassBooking> mine(String email) {
        return bookings.findByMemberIdOrderByCreatedAtDesc(portal.member(email).id);
    }

    public List<ClassCard> available(String email) {
        Member member = portal.member(email);
        Membership membership = memberships.findByMemberId(member.id).orElse(null);
        Set<UUID> mine = new HashSet<>();
        bookings
            .findByMemberIdOrderByCreatedAtDesc(member.id)
            .stream()
            .filter(b -> b.status.equals("CONFIRMADA"))
            .forEach(b -> mine.add(b.schedule.id));
        return schedules
            .findAllByOrderByDateAscHoraInicioAsc()
            .stream()
            .filter(
                s ->
                    !s.cancelled &&
                    s.coach != null &&
                    s.coach.enabled &&
                    !s.coach.deleted &&
                    future(s)
            )
            .map(s ->
                new ClassCard(
                    s,
                    s.cupoMaximo - bookings.countByScheduleIdAndStatus(s.id, "CONFIRMADA"),
                    mine.contains(s.id),
                    membership != null &&
                        membership.activeOn(portal.today()) &&
                        membership.activeOn(s.date)
                )
            )
            .toList();
    }

    private boolean future(ClassSchedule s) {
        return LocalDateTime.of(s.date, s.horaInicio).isAfter(LocalDateTime.now(portal.clock()));
    }

    @Transactional
    public void reserve(String email, UUID scheduleId) {
        guard.lock();
        Member member = portal.member(email);
        if (
            !member.role.equals("MEMBER") || !member.enabled || member.deleted
        ) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        ClassSchedule s = schedules
            .findById(scheduleId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (
            s.cancelled || s.coach == null || !s.coach.enabled || s.coach.deleted || !future(s)
        ) throw new IllegalArgumentException("Esta clase ya no admite reservas.");
        Membership membership = memberships.findByMemberId(member.id).orElse(null);
        if (
            membership == null ||
            !membership.activeOn(portal.today()) ||
            !membership.activeOn(s.date)
        ) throw new IllegalArgumentException(
            "Necesitas una membresía activa hoy y en la fecha de la clase."
        );
        ClassBooking booking = bookings.findByScheduleIdAndMemberId(s.id, member.id).orElse(null);
        if (booking != null && booking.status.equals("CONFIRMADA")) return;
        if (
            bookings.countByScheduleIdAndStatus(s.id, "CONFIRMADA") >= s.cupoMaximo
        ) throw new IllegalArgumentException("La clase ya no tiene cupos disponibles.");
        if (
            bookings
                .findByMemberIdOrderByCreatedAtDesc(member.id)
                .stream()
                .anyMatch(
                    b ->
                        b.status.equals("CONFIRMADA") &&
                        !b.schedule.cancelled &&
                        b.schedule.date.equals(s.date) &&
                        b.schedule.horaInicio.isBefore(s.horaFin) &&
                        b.schedule.horaFin.isAfter(s.horaInicio)
                )
        ) throw new IllegalArgumentException("Ya tienes otra clase reservada en ese horario.");
        if (booking == null) {
            booking = new ClassBooking();
            booking.member = member;
            booking.schedule = s;
        }
        booking.status = "CONFIRMADA";
        booking.createdAt = portal.clock().instant();
        bookings.saveAndFlush(booking);
    }

    @Transactional
    public void cancel(String email, UUID id) {
        guard.lock();
        Member member = portal.member(email);
        ClassBooking booking = bookings
            .findById(id)
            .filter(b -> b.member.id.equals(member.id))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!future(booking.schedule)) throw new IllegalArgumentException(
            "La clase ya comenzó; no se puede cancelar la reserva."
        );
        booking.status = "CANCELADA";
    }
}
