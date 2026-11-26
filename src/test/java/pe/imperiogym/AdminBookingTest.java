package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import pe.imperiogym.dto.*;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;
import pe.imperiogym.service.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminBookingTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MemberRepository members;

    @Autowired
    ClassScheduleRepository schedules;

    @Autowired
    CoachAvailabilityRepository availability;

    @Autowired
    ClassBookingRepository bookings;

    @Autowired
    MembershipRepository memberships;

    @Autowired
    CoachService coaches;

    @Autowired
    ScheduleService agenda;

    @Autowired
    BookingService reservations;

    @Autowired
    PortalService portal;

    @Autowired
    PasswordEncoder encoder;

    Member admin, coach, coach2, alice, bob;
    LocalDate date;

    @BeforeEach
    void setup() {
        clean();
        date = portal.today().plusDays(2);
        admin = person("Admin", "admin.test@example.test", "ADMIN");
        coach = coaches.create(
            admin.email,
            new AdminForms.CoachCreate(
                "Coach uno",
                "coach.one@example.test",
                "",
                "Fuerza",
                "Coach123!",
                "Coach123!"
            )
        );
        coach2 = coaches.create(
            admin.email,
            new AdminForms.CoachCreate(
                "Coach dos",
                "coach.two@example.test",
                "",
                "Cardio",
                "Coach123!",
                "Coach123!"
            )
        );
        alice = person("Alice", "alice@example.test", "MEMBER");
        bob = person("Bob", "bob@example.test", "MEMBER");
        for (Member c : List.of(coach, coach2))
            coaches.addAvailability(
                admin.email,
                c.id,
                new AdminForms.Availability(date, LocalTime.of(8, 0), LocalTime.of(18, 0))
            );
    }

    void clean() {
        for (String table : List.of(
            "class_bookings",
            "payment_orders",
            "coach_availability",
            "class_schedules",
            "freeze_requests",
            "purchase_intents",
            "memberships",
            "members"
        ))
            jdbc.update("DELETE FROM gym." + table);
    }

    @AfterEach
    void teardown() {
        clean();
    }

    Member person(String name, String email, String role) {
        Member m = new Member(name, email, encoder.encode("Persona123!"));
        m.role = role;
        return members.saveAndFlush(m);
    }

    Forms.Schedule form(Member c, int start, int end, int cap, String room) {
        return new Forms.Schedule(
            "Clase fuerza",
            date,
            LocalTime.of(start, 0),
            LocalTime.of(end, 0),
            cap,
            c.id,
            room
        );
    }

    void activate(Member m, LocalDate end) {
        Membership membership = new Membership();
        membership.member = m;
        membership.plan = portal.plan("monthly");
        membership.startsOn = portal.today();
        membership.endsOn = end;
        memberships.saveAndFlush(membership);
    }

    @Test
    void adminScreensRenderAndAreRestricted() throws Exception {
        for (String url : List.of(
            "/admin",
            "/admin/coaches",
            "/admin/coaches/nuevo",
            "/admin/clientes",
            "/admin/pagos",
            "/gestion/horarios",
            "/admin/coaches/" + coach.id + "/editar",
            "/gestion/coaches/" + coach.id + "/disponibilidad"
        ))
            mvc.perform(get(url).with(user(admin.email).roles("ADMIN"))).andExpect(status().isOk());
        mvc
            .perform(get("/admin/coaches").with(user(coach.email).roles("COACH")))
            .andExpect(status().isForbidden());
        mvc
            .perform(get("/admin/clientes").with(user(alice.email).roles("MEMBER")))
            .andExpect(status().isForbidden());
        mvc
            .perform(
                post("/admin/coaches/" + coach.id + "/eliminar").with(
                    user(admin.email).roles("ADMIN")
                )
            )
            .andExpect(status().isForbidden());
        mvc
            .perform(get("/coach").with(user(coach.email).roles("COACH")))
            .andExpect(status().isOk());
        mvc
            .perform(get("/clases").with(user(alice.email).roles("MEMBER")))
            .andExpect(status().isOk());
        mvc
            .perform(get("/pagos").with(user(alice.email).roles("MEMBER")))
            .andExpect(status().isOk());
    }

    @Test
    void editUsesHtmlCompatibleDatesAndTimes() throws Exception {
        ClassSchedule schedule = agenda.create(admin.email, form(coach, 9, 10, 2, "Sala A"));
        String html = mvc
            .perform(
                get("/gestion/horarios/" + schedule.id + "/editar").with(
                    user(admin.email).roles("ADMIN")
                )
            )
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        assertThat(html).contains("value=\"" + date + "\"");
        assertThat(html).contains("value=\"09:00:00\"").contains("value=\"10:00:00\"");
    }

    @Test
    void coachCrudAndDisabledSessionAreEnforced() throws Exception {
        assertThat(encoder.matches("Coach123!", coach.passwordHash)).isTrue();
        coaches.update(
            admin.email,
            coach.id,
            new AdminForms.CoachEdit("Nuevo nombre", coach.email, "999", "Funcional", false)
        );
        mvc
            .perform(get("/coach").with(user(coach.email).roles("COACH")))
            .andExpect(redirectedUrl("/login?disabled"));
        coaches.update(
            admin.email,
            coach.id,
            new AdminForms.CoachEdit("Nuevo nombre", coach.email, "999", "Funcional", true)
        );
        coaches.delete(admin.email, coach.id);
        assertThat(members.findById(coach.id).orElseThrow().deleted).isTrue();
        assertThat(coaches.coaches())
            .extracting(c -> c.id)
            .doesNotContain(coach.id);
        assertThatThrownBy(() -> coaches.delete(coach2.email, coach2.id)).isInstanceOf(
            org.springframework.web.server.ResponseStatusException.class
        );
    }

    @Test
    void overlapsAvailabilityAndOwnershipAreEnforced() {
        ClassSchedule first = agenda.create(admin.email, form(coach, 9, 10, 2, "Sala A"));
        assertThatThrownBy(() ->
            agenda.create(admin.email, form(coach, 9, 11, 2, "Sala B"))
        ).hasMessageContaining("cruza");
        assertThatThrownBy(() ->
            agenda.create(admin.email, form(coach2, 9, 10, 2, " sala a "))
        ).hasMessageContaining("cruza");
        assertThatThrownBy(() ->
            agenda.create(admin.email, form(coach, 18, 19, 2, "Sala C"))
        ).hasMessageContaining("disponibilidad");
        assertThatThrownBy(() ->
            agenda.create(coach.email, form(coach2, 11, 12, 2, "Sala C"))
        ).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThatThrownBy(() ->
            agenda.update(coach2.email, first.id, form(coach2, 11, 12, 2, "Sala C"))
        ).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        agenda.update(admin.email, first.id, form(coach, 10, 11, 3, "Sala A"));
        agenda.create(admin.email, form(coach, 11, 12, 3, "Sala A")); // Adjacent slots are allowed.
        assertThatThrownBy(() ->
            coaches.removeAvailability(
                admin.email,
                coach.id,
                availability.findByCoachIdAndDate(coach.id, date).getFirst().id
            )
        ).hasMessageContaining("clases asignadas");
        assertThatThrownBy(() -> coaches.delete(admin.email, coach.id)).hasMessageContaining(
            "clases futuras"
        );
    }

    @Test
    void membershipCapacityCancellationAndClientOverlapAreEnforced() {
        ClassSchedule s = agenda.create(admin.email, form(coach, 9, 10, 1, "Sala A"));
        assertThatThrownBy(() -> reservations.reserve(alice.email, s.id)).hasMessageContaining(
            "membresía activa"
        );
        activate(alice, date.minusDays(1));
        assertThatThrownBy(() -> reservations.reserve(alice.email, s.id)).hasMessageContaining(
            "fecha"
        );
        Membership m = memberships.findByMemberId(alice.id).orElseThrow();
        m.endsOn = date.plusDays(5);
        memberships.saveAndFlush(m);
        activate(bob, date.plusDays(5));
        reservations.reserve(alice.email, s.id);
        reservations.reserve(alice.email, s.id);
        assertThat(bookings.countByScheduleIdAndStatus(s.id, "CONFIRMADA")).isEqualTo(1);
        assertThatThrownBy(() -> reservations.reserve(bob.email, s.id)).hasMessageContaining(
            "cupos"
        );
        ClassSchedule simultaneous = agenda.create(admin.email, form(coach2, 9, 10, 2, "Sala B"));
        assertThatThrownBy(() ->
            reservations.reserve(alice.email, simultaneous.id)
        ).hasMessageContaining("otra clase");
        assertThatThrownBy(() ->
            agenda.update(admin.email, s.id, form(coach, 10, 11, 1, "Sala A"))
        ).hasMessageContaining("clientes con reserva");
        ClassBooking b = bookings.findByScheduleIdAndMemberId(s.id, alice.id).orElseThrow();
        assertThatThrownBy(() -> reservations.cancel(bob.email, b.id)).isInstanceOf(
            org.springframework.web.server.ResponseStatusException.class
        );
        reservations.cancel(alice.email, b.id);
        reservations.reserve(bob.email, s.id);
        agenda.cancel(admin.email, s.id);
        assertThat(bookings.countByScheduleIdAndStatus(s.id, "CONFIRMADA")).isZero();
        assertThatThrownBy(() -> reservations.reserve(alice.email, s.id)).hasMessageContaining(
            "no admite"
        );
    }

    @Test
    void concurrentBookingsCannotExceedCapacity() throws Exception {
        ClassSchedule s = agenda.create(admin.email, form(coach, 9, 10, 1, "Sala A"));
        activate(alice, date);
        activate(bob, date);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = pool.invokeAll(
                List.of(
                    (Callable<Boolean>) () -> reserve(alice, s),
                    (Callable<Boolean>) () -> reserve(bob, s)
                )
            );
            assertThat(
                futures
                    .stream()
                    .map(f -> {
                        try {
                            return f.get();
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .filter(Boolean::booleanValue)
                    .count()
            ).isEqualTo(1);
        }
        assertThat(bookings.countByScheduleIdAndStatus(s.id, "CONFIRMADA")).isEqualTo(1);
    }

    boolean reserve(Member m, ClassSchedule s) {
        try {
            reservations.reserve(m.email, s.id);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Test
    void concurrentSchedulesCannotOverlap() throws Exception {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var work = (Callable<Boolean>) () -> {
                try {
                    agenda.create(admin.email, form(coach, 9, 10, 2, "Sala A"));
                    return true;
                } catch (IllegalArgumentException e) {
                    return false;
                }
            };
            var results = pool.invokeAll(List.of(work, work));
            assertThat(results.get(0).get() ^ results.get(1).get()).isTrue();
        }
        assertThat(schedules.count()).isEqualTo(1);
    }
}
