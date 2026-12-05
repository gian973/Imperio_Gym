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
import org.springframework.mock.web.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import pe.imperiogym.dto.Forms;
import pe.imperiogym.model.FreezeRequest;
import pe.imperiogym.model.Member;
import pe.imperiogym.model.Membership;
import pe.imperiogym.repository.FreezeRepository;
import pe.imperiogym.repository.IntentRepository;
import pe.imperiogym.repository.MemberRepository;
import pe.imperiogym.repository.MembershipRepository;
import pe.imperiogym.service.PortalService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PortalIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    PortalService service;

    @Autowired
    MemberRepository members;

    @Autowired
    MembershipRepository memberships;

    @Autowired
    IntentRepository intents;

    @Autowired
    FreezeRepository freezes;

    @Autowired
    PasswordEncoder encoder;

    Member ana, bea;

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach
    void prepare() {
        jdbc.update("DELETE FROM gym.class_bookings");
        jdbc.update("DELETE FROM gym.payment_orders");
        jdbc.update("DELETE FROM gym.coach_availability");
        jdbc.update("DELETE FROM gym.class_schedules");

        freezes.deleteAll();
        intents.deleteAll();
        memberships.deleteAll();
        members.deleteAll();
        ana = members.save(
            new Member("Ana Socia", "ana@example.test", encoder.encode("ClaveSegura2026"))
        );
        bea = members.save(
            new Member("Bea Socia", "bea@example.test", encoder.encode("OtraClave2026"))
        );
    }

    Membership active(Member member) {
        Membership m = new Membership();
        m.member = member;
        m.plan = service.plan("monthly");
        m.startsOn = service.today().minusDays(5);
        m.endsOn = service.today().plusDays(25);
        return memberships.save(m);
    }

    @Test
    void pagesRenderAndRequireAuthentication() throws Exception {
        mvc
            .perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("89.99")));
        mvc.perform(get("/cuenta")).andExpect(status().is3xxRedirection());
        for (String url : List.of("/login", "/registro", "/actuator/health"))
            mvc.perform(get(url)).andExpect(status().isOk());
        for (String url : List.of("/cuenta", "/solicitudes", "/preferencias", "/renovar"))
            mvc.perform(get(url).with(user(ana.email))).andExpect(status().isOk());
    }

    @Test
    void loginAndLogoutKeepCsrf() throws Exception {
        mvc
            .perform(
                post("/login")
                    .with(csrf())
                    .param("email", ana.email)
                    .param("password", "ClaveSegura2026")
            )
            .andExpect(redirectedUrl("/continuar"));
        mvc
            .perform(
                post("/login")
                    .with(csrf())
                    .param("email", ana.email)
                    .param("password", "incorrecta")
            )
            .andExpect(redirectedUrl("/login?error"));
        mvc.perform(post("/compras").with(user(ana.email))).andExpect(status().isForbidden());
        mvc.perform(post("/logout").with(user(ana.email))).andExpect(status().isForbidden());
        mvc
            .perform(post("/logout").with(user(ana.email)).with(csrf()))
            .andExpect(redirectedUrl("/?salida"));
    }

    @Test
    void registrationHashesPasswordAndRetainsPlan() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/seleccionar/two").session(session)).andExpect(redirectedUrl("/registro"));
        mvc
            .perform(
                post("/registro")
                    .session(session)
                    .with(csrf())
                    .param("name", "Nueva Socia")
                    .param("email", " NUEVA@example.test ".trim())
                    .param("password", "ClaveNueva2026")
                    .param("confirmPassword", "ClaveNueva2026")
                    .param("terms", "true")
            )
            .andExpect(redirectedUrl("/login"));
        Member saved = service.member("nueva@example.test");
        assertThat(saved.passwordHash).startsWith("$2a$");
        assertThat(encoder.matches("ClaveNueva2026", saved.passwordHash)).isTrue();
        mvc
            .perform(get("/continuar").session(session).with(user(saved.email)))
            .andExpect(redirectedUrl("/resumen"));
        mvc
            .perform(get("/resumen").session(session).with(user(saved.email)))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("114.99")));
    }

    @Test
    void invalidRegistrationIsRejectedOnServer() throws Exception {
        mvc
            .perform(
                post("/registro")
                    .with(csrf())
                    .param("name", "")
                    .param("email", "invalido")
                    .param("password", "corta")
            )
            .andExpect(status().isOk())
            .andExpect(model().attributeHasErrors("registration"));
        assertThat(members.count()).isEqualTo(2);
    }

    @Test
    void pendingPurchaseUsesServerPriceAndDoesNotActivateMembership() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("selectedPlan", "two");
        for (int i = 0; i < 2; i++) mvc
            .perform(
                post("/compras")
                    .session(session)
                    .with(user(ana.email))
                    .with(csrf())
                    .param("amount", "0.01")
                    .param("memberId", bea.id.toString())
            )
            .andExpect(redirectedUrl("/cuenta"));
        var savedIntents = intents.findByMemberIdOrderByCreatedAtDesc(ana.id);
        assertThat(savedIntents).hasSize(1);
        assertThat(savedIntents.getFirst().amount).isEqualByComparingTo("114.99");
        assertThat(savedIntents.getFirst().status).isEqualTo("PENDIENTE_DE_PAGO");
        assertThat(memberships.count()).isZero();
        assertThat(intents.findByMemberIdOrderByCreatedAtDesc(bea.id)).isEmpty();
    }

    @Test
    void concurrentPostsCreateOnlyOnePendingIntent() throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Callable<UUID>> tasks = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i ->
                    (Callable<UUID>) () -> service.purchase(ana.id, "monthly", "COMPRA").id
                )
                .toList();
            Set<UUID> ids = new HashSet<>();
            for (var result : executor.invokeAll(tasks)) ids.add(result.get());
            assertThat(ids).hasSize(1);
        }
        assertThat(intents.count()).isEqualTo(1);
        assertThat(memberships.count()).isZero();
    }

    @Test
    void renewalNeverChangesMembershipOrValidity() throws Exception {
        Membership before = active(ana);
        LocalDate expiry = before.endsOn;
        MockHttpSession session = new MockHttpSession();
        mvc
            .perform(
                post("/renovar")
                    .session(session)
                    .with(user(ana.email))
                    .with(csrf())
                    .param("planId", "three")
            )
            .andExpect(redirectedUrl("/resumen"));
        mvc
            .perform(post("/compras").session(session).with(user(ana.email)).with(csrf()))
            .andExpect(redirectedUrl("/cuenta"));
        Membership after = memberships.findByMemberId(ana.id).orElseThrow();
        assertThat(after.endsOn).isEqualTo(expiry);
        assertThat(after.plan.id).isEqualTo("monthly");
        assertThat(after.status).isEqualTo("ACTIVA");
    }

    @Test
    void membersCannotSeeEachOthersOperationsOrAttachments() throws Exception {
        active(ana);
        service.purchase(ana.id, "three", "COMPRA");
        FreezeRequest r = service.freeze(
            ana.id,
            new Forms.Freeze(
                "Salud",
                service.today(),
                service.today().plusDays(2),
                "Motivo privado de Ana"
            ),
            null
        );
        mvc
            .perform(get("/solicitudes").with(user(bea.email)))
            .andExpect(
                content().string(
                    org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Motivo privado de Ana")
                    )
                )
            );
        mvc
            .perform(get("/solicitudes/" + r.id + "/documento").with(user(bea.email)))
            .andExpect(status().isNotFound());
        mvc
            .perform(get("/cuenta").with(user(bea.email)))
            .andExpect(
                content().string(
                    org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("179.99"))
                )
            );
    }

    @Test
    void freezeSubmissionPersistsAndDoesNotExtendMembership() throws Exception {
        Membership m = active(ana);
        mvc
            .perform(
                multipart("/solicitudes")
                    .with(user(ana.email))
                    .with(csrf())
                    .param("kind", "Viaje")
                    .param("start", service.today().toString())
                    .param("end", service.today().plusDays(3).toString())
                    .param("reason", "Viaje familiar programado")
            )
            .andExpect(redirectedUrl("/solicitudes"));
        var requests = freezes.findByMemberIdOrderByCreatedAtDesc(ana.id);
        assertThat(requests).hasSize(1);
        assertThat(requests.getFirst().status).isEqualTo("ENVIADA");
        assertThat(requests.getFirst().filePath).isNull();
        assertThat(memberships.findByMemberId(ana.id).orElseThrow().endsOn).isEqualTo(m.endsOn);
        mvc
            .perform(get("/solicitudes").with(user(ana.email)))
            .andExpect(status().isOk())
            .andExpect(
                content().string(org.hamcrest.Matchers.containsString("Viaje familiar programado"))
            );
    }

    @Test
    void invalidFreezeDatesAndOverlapsAreRejected() {
        active(ana);
        assertThatThrownBy(() ->
            service.freeze(
                ana.id,
                new Forms.Freeze(
                    "Salud",
                    service.today().minusDays(1),
                    service.today(),
                    "Motivo suficientemente largo"
                ),
                null
            )
        ).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
            service.freeze(
                ana.id,
                new Forms.Freeze(
                    "Salud",
                    service.today(),
                    service.today().plusDays(26),
                    "Motivo suficientemente largo"
                ),
                null
            )
        ).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
            service.freeze(
                bea.id,
                new Forms.Freeze(
                    "Salud",
                    service.today(),
                    service.today(),
                    "Motivo suficientemente largo"
                ),
                null
            )
        ).isInstanceOf(IllegalArgumentException.class);
        var f = new Forms.Freeze(
            "Salud",
            service.today(),
            service.today().plusDays(1),
            "Motivo suficientemente largo"
        );
        service.freeze(ana.id, f, null);
        assertThatThrownBy(() -> service.freeze(ana.id, f, null)).isInstanceOf(
            IllegalArgumentException.class
        );
        assertThat(freezes.count()).isEqualTo(1);
    }

    @Test
    void storageFailureNeverClaimsSubmission() throws Exception {
        active(ana);
        var file = new MockMultipartFile(
            "document",
            "sustento.pdf",
            "application/pdf",
            "%PDF-1.7 test".getBytes()
        );
        mvc
            .perform(
                multipart("/solicitudes")
                    .file(file)
                    .with(user(ana.email))
                    .with(csrf())
                    .param("kind", "Salud")
                    .param("start", service.today().toString())
                    .param("end", service.today().plusDays(1).toString())
                    .param("reason", "Motivo de salud válido")
            )
            .andExpect(status().isOk())
            .andExpect(model().attributeHasErrors("freeze"));
        assertThat(freezes.count()).isZero();
    }

    @Test
    void invalidAndOversizeFilesAreRejected() {
        active(ana);
        var f = new Forms.Freeze(
            "Salud",
            service.today(),
            service.today(),
            "Motivo de salud válido"
        );
        assertThatThrownBy(() ->
            service.freeze(
                ana.id,
                f,
                new MockMultipartFile(
                    "document",
                    "f.pdf",
                    "application/pdf",
                    "<script>bad</script>".getBytes()
                )
            )
        ).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
            service.freeze(
                ana.id,
                f,
                new MockMultipartFile("document", "f.pdf", "application/pdf", new byte[5242881])
            )
        ).isInstanceOf(IllegalArgumentException.class);
        assertThat(freezes.count()).isZero();
    }

    @Test
    void notificationPreferencesArePersistentAndValidated() throws Exception {
        mvc
            .perform(
                post("/preferencias")
                    .with(user(ana.email))
                    .with(csrf())
                    .param("whatsapp", "true")
                    .param("phone", "+51987654321")
                    .param("notice7", "true")
            )
            .andExpect(redirectedUrl("/preferencias"));
        Member saved = service.member(ana.email);
        assertThat(saved.whatsapp).isTrue();
        assertThat(saved.phone).isEqualTo("+51987654321");
        assertThatThrownBy(() ->
            service.preferences(ana.id, new Forms.Preferences(true, "123", true, false))
        ).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void businessClockUsesLima() {
        assertThat(service.clock().getZone()).isEqualTo(ZoneId.of("America/Lima"));
    }

    @Test
    void publicAccessibilityPrivacyAndMobileAlternativeControlsAreAvailable() throws Exception {
        mvc
            .perform(get("/accesibilidad-privacidad"))
            .andExpect(status().isOk())
            .andExpect(
                content().string(
                    org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Declaración de Accesibilidad"),
                        org.hamcrest.Matchers.containsString("29733"),
                        org.hamcrest.Matchers.containsString("Parcialmente conforme")
                    )
                )
            );
        mvc
            .perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(
                content().string(
                    org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("data-plan-carousel"),
                        org.hamcrest.Matchers.containsString("data-carousel-prev"),
                        org.hamcrest.Matchers.containsString("data-carousel-next"),
                        org.hamcrest.Matchers.containsString("mobile-bottom-nav"),
                        org.hamcrest.Matchers.containsString("/accesibilidad-privacidad")
                    )
                )
            );
        mvc
            .perform(get("/cuenta").with(user(ana.email).roles("MEMBER")))
            .andExpect(status().isOk())
            .andExpect(
                content().string(
                    org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("site-header-portal"),
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("class=\"portal-nav\""))
                    )
                )
            );
    }
}
