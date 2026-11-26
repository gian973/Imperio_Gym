package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import pe.imperiogym.model.Member;
import pe.imperiogym.repository.ClassScheduleRepository;
import pe.imperiogym.repository.MemberRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiveValidationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    MemberRepository members;

    @Autowired
    ClassScheduleRepository schedules;

    @Autowired
    PasswordEncoder passwords;

    Member member;
    Member coach;
    final java.time.LocalDate classDate = java.time.LocalDate.now(
        java.time.ZoneId.of("America/Lima")
    ).plusDays(2);

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach
    void setup() {
        jdbc.update("DELETE FROM gym.class_bookings");
        jdbc.update("DELETE FROM gym.payment_orders");
        jdbc.update("DELETE FROM gym.coach_availability");
        jdbc.update("DELETE FROM gym.class_schedules");

        member = members.save(
            new Member("Validaciones", "validations@example.test", passwords.encode("Anterior123!"))
        );
        member.role = "ADMIN";
        members.saveAndFlush(member);
        coach = members.saveAndFlush(
            new Member(
                "Coach validaciones",
                "coach.validation@example.test",
                passwords.encode("Coach123!")
            )
        );
        coach.role = "COACH";
        members.saveAndFlush(coach);
        jdbc.update(
            "INSERT INTO gym.coach_availability(id,coach_id,available_date,starts_at,ends_at) VALUES(?,?,?,?,?)",
            java.util.UUID.randomUUID(),
            coach.id,
            classDate,
            java.time.LocalTime.of(8, 0),
            java.time.LocalTime.of(18, 0)
        );
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM gym.class_bookings");
        jdbc.update("DELETE FROM gym.coach_availability");
        schedules.deleteAll();
        members.deleteById(coach.id);
        members.findByEmail("eight@example.test").ifPresent(members::delete);
        members.deleteById(member.id);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "Abc123!",
            "abcdefgh1",
            "ABCDEFGH1",
            "Abcdefgh",
            "Abcdefgh                                ",
            "Abc1éééééééééééééééééééééééééééééééééééé",
        }
    )
    void weakPasswordsAreRejectedWithoutJavascript(String value) throws Exception {
        mvc
            .perform(
                post("/registro")
                    .with(csrf())
                    .param("name", "Persona")
                    .param("email", "eight@example.test")
                    .param("password", value)
                    .param("confirmPassword", value)
                    .param("terms", "true")
            )
            .andExpect(status().isOk())
            .andExpect(model().attributeHasFieldErrors("registration", "password"));
        assertThat(members.findByEmail("eight@example.test")).isEmpty();
    }

    @Test
    void confirmationRequiredAndMustMatchAndEightCharactersAccepted() throws Exception {
        for (String confirmation : new String[] { "", "Abcd123! " }) {
            mvc
                .perform(
                    post("/registro")
                        .with(csrf())
                        .param("name", "Persona")
                        .param("email", "eight@example.test")
                        .param("password", "Abcd123!")
                        .param("confirmPassword", confirmation)
                        .param("terms", "true")
                )
                .andExpect(model().attributeHasFieldErrors("registration", "confirmPassword"));
        }
        mvc
            .perform(
                post("/registro")
                    .with(csrf())
                    .param("name", "Persona")
                    .param("email", "eight@example.test")
                    .param("password", "Abcd123!")
                    .param("confirmPassword", "Abcd123!")
                    .param("terms", "true")
                    .param("role", "ADMIN")
            )
            .andExpect(redirectedUrl("/login"));
        assertThat(members.findByEmail("eight@example.test").orElseThrow().role).isEqualTo(
            "MEMBER"
        );
    }

    @Test
    void duplicateEmailShowsFieldError() throws Exception {
        mvc
            .perform(
                post("/registro")
                    .with(csrf())
                    .param("name", "Persona")
                    .param("email", member.email)
                    .param("password", "Abcd123!")
                    .param("confirmPassword", "Abcd123!")
                    .param("terms", "true")
            )
            .andExpect(model().attributeHasFieldErrors("registration", "email"));
    }

    @Test
    void malformedValuesDoNotBreakCrossFieldValidation() throws Exception {
        mvc
            .perform(
                post("/registro")
                    .with(csrf())
                    .param("name", "Persona")
                    .param("email", "eight@example.test")
                    .param("password", "Abcd123!")
                    .param("confirmPassword", "distinta")
                    .param("terms", "invalid")
            )
            .andExpect(status().isOk())
            .andExpect(model().attributeHasErrors("registration"));
        mvc
            .perform(
                post("/gestion/horarios")
                    .with(user(member.email).roles("COACH"))
                    .with(csrf())
                    .param("name", "Fuerza")
                    .param("date", classDate.toString())
                    .param("coachId", coach.id.toString())
                    .param("room", "Sala principal")
                    .param("horaInicio", "10:00")
                    .param("horaFin", "09:00")
                    .param("cupoMaximo", "abc")
            )
            .andExpect(status().isOk())
            .andExpect(model().attributeHasErrors("schedule"));
    }

    @Test
    void passwordChangeRequiresCurrentPasswordAndMatchingStrongReplacement() throws Exception {
        mvc.perform(get("/seguridad")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/seguridad").with(user(member.email))).andExpect(status().isOk());
        mvc
            .perform(
                post("/seguridad")
                    .with(user(member.email))
                    .with(csrf())
                    .param("currentPassword", "incorrecta")
                    .param("password", "Nueva123!")
                    .param("confirmPassword", "Nueva123!")
            )
            .andExpect(model().attributeHasFieldErrors("passwordChange", "currentPassword"));
        mvc
            .perform(
                post("/seguridad")
                    .with(user(member.email))
                    .with(csrf())
                    .param("currentPassword", "Anterior123!")
                    .param("password", "Nueva123!")
                    .param("confirmPassword", "distinta")
            )
            .andExpect(model().attributeHasFieldErrors("passwordChange", "confirmPassword"));
        mvc
            .perform(
                post("/seguridad")
                    .with(user(member.email))
                    .with(csrf())
                    .param("currentPassword", "Anterior123!")
                    .param("password", "débil")
                    .param("confirmPassword", "débil")
            )
            .andExpect(model().attributeHasFieldErrors("passwordChange", "password"));
        assertThat(
            passwords.matches(
                "Anterior123!",
                members.findById(member.id).orElseThrow().passwordHash
            )
        ).isTrue();
        mvc
            .perform(
                post("/seguridad")
                    .with(user(member.email))
                    .with(csrf())
                    .param("currentPassword", "Anterior123!")
                    .param("password", "Nueva123!")
                    .param("confirmPassword", "Nueva123!")
            )
            .andExpect(redirectedUrl("/login?passwordChanged"));
        assertThat(
            passwords.matches("Nueva123!", members.findById(member.id).orElseThrow().passwordHash)
        ).isTrue();
    }

    @Test
    void schedulesRequireStaffAndCsrf() throws Exception {
        mvc.perform(get("/gestion/horarios")).andExpect(status().is3xxRedirection());
        mvc
            .perform(get("/gestion/horarios").with(user(member.email)))
            .andExpect(status().isForbidden());
        mvc
            .perform(post("/gestion/horarios").with(user(member.email)).with(csrf()))
            .andExpect(status().isForbidden());
        mvc
            .perform(post("/gestion/horarios").with(user(member.email).roles("ADMIN")))
            .andExpect(status().isForbidden());
        for (String role : new String[] { "ADMIN", "COACH" }) {
            mvc
                .perform(get("/gestion/horarios").with(user(member.email).roles(role)))
                .andExpect(status().isOk());
            mvc
                .perform(
                    post("/gestion/horarios")
                        .with(user(member.email).roles(role))
                        .with(csrf())
                        .param("name", "Fuerza")
                        .param("date", classDate.toString())
                        .param("coachId", coach.id.toString())
                        .param("room", "Sala principal")
                        .param("horaInicio", role.equals("ADMIN") ? "09:00" : "10:00")
                        .param("horaFin", role.equals("ADMIN") ? "10:00" : "11:00")
                        .param("cupoMaximo", "12")
                )
                .andExpect(redirectedUrl("/gestion/horarios"));
        }
        assertThat(schedules.count()).isEqualTo(2);
    }

    @Test
    void scheduleRejectsReversedOrEqualTimesAndNonPositiveOrFractionalCapacity() throws Exception {
        for (String end : new String[] { "08:59", "09:00" }) {
            mvc
                .perform(
                    post("/gestion/horarios")
                        .with(user(member.email).roles("COACH"))
                        .with(csrf())
                        .param("name", "Fuerza")
                        .param("date", classDate.toString())
                        .param("coachId", coach.id.toString())
                        .param("room", "Sala principal")
                        .param("horaInicio", "09:00")
                        .param("horaFin", end)
                        .param("cupoMaximo", "12")
                )
                .andExpect(model().attributeHasFieldErrors("schedule", "horaFin"));
        }
        for (String capacity : new String[] { "0", "-1", "1.5", "abc", "2147483648", "" }) {
            mvc
                .perform(
                    post("/gestion/horarios")
                        .with(user(member.email).roles("ADMIN"))
                        .with(csrf())
                        .param("name", "Fuerza")
                        .param("date", classDate.toString())
                        .param("coachId", coach.id.toString())
                        .param("room", "Sala principal")
                        .param("horaInicio", "09:00")
                        .param("horaFin", "10:00")
                        .param("cupoMaximo", capacity)
                )
                .andExpect(model().attributeHasFieldErrors("schedule", "cupoMaximo"));
        }
        assertThat(schedules.count()).isZero();
    }
}
