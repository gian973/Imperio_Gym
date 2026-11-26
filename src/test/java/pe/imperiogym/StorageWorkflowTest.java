package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
import pe.imperiogym.service.StorageService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StorageWorkflowTest {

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
    MockMvc mvc;

    @MockitoBean
    StorageService storage;

    Member member;
    MockMultipartFile file = new MockMultipartFile(
        "document",
        "sustento.pdf",
        "application/pdf",
        "%PDF-1.7 evidence".getBytes()
    );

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
        member = members.save(
            new Member("Socia adjuntos", "adjuntos@example.test", "not-used-for-login")
        );
        Membership m = new Membership();
        m.member = member;
        m.plan = service.plan("monthly");
        m.startsOn = service.today();
        m.endsOn = service.today().plusMonths(1);
        memberships.save(m);
    }

    Forms.Freeze form() {
        return new Forms.Freeze(
            "Salud",
            service.today(),
            service.today().plusDays(1),
            "Sustento para revisión médica"
        );
    }

    @Test
    void successfulUploadPersistsMetadataAndOwnerCanDownload() throws Exception {
        when(storage.upload(eq(member.id), any(UUID.class), any())).thenReturn(
            new StorageService.Upload(
                "private/path.pdf",
                "sustento.pdf",
                "application/pdf",
                file.getSize()
            )
        );
        when(storage.download("private/path.pdf")).thenReturn(file.getBytes());
        FreezeRequest r = service.freeze(member.id, form(), file);
        assertThat(service.ownRequest(r.id, member.id).fileSize).isEqualTo(file.getSize());
        mvc
            .perform(get("/solicitudes/" + r.id + "/documento").with(user(member.email)))
            .andExpect(status().isOk())
            .andExpect(
                header().string("Content-Disposition", "attachment; filename=\"sustento.pdf\"")
            )
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(content().bytes(file.getBytes()));
        verify(storage, never()).deleteQuietly(anyString());
    }

    @Test
    void otherMemberCannotFetchAStoredObject() throws Exception {
        Member other = members.save(
            new Member("Otra socia", "otra@example.test", "not-used-for-login")
        );
        when(storage.upload(eq(member.id), any(UUID.class), any())).thenReturn(
            new StorageService.Upload(
                "private/path.pdf",
                "sustento.pdf",
                "application/pdf",
                file.getSize()
            )
        );
        FreezeRequest r = service.freeze(member.id, form(), file);
        mvc
            .perform(get("/solicitudes/" + r.id + "/documento").with(user(other.email)))
            .andExpect(status().isNotFound());
        verify(storage, never()).download(anyString());
    }

    @Test
    void failedStorageUploadDoesNotPersistRequest() {
        when(storage.upload(eq(member.id), any(UUID.class), any())).thenThrow(
            new IllegalArgumentException("Carga fallida")
        );
        assertThatThrownBy(() -> service.freeze(member.id, form(), file)).isInstanceOf(
            IllegalArgumentException.class
        );
        assertThat(freezes.count()).isZero();
    }

    @Test
    void databaseFailureCompensatesUploadedObject() {
        when(storage.upload(eq(member.id), any(UUID.class), any())).thenReturn(
            new StorageService.Upload(
                "private/path.pdf",
                "sustento.pdf",
                "application/pdf",
                file.getSize()
            )
        );
        var invalid = new Forms.Freeze("Salud", service.today(), service.today().plusDays(1), "x");
        assertThatThrownBy(() -> service.freeze(member.id, invalid, file)).isInstanceOf(
            org.springframework.dao.DataIntegrityViolationException.class
        );
        verify(storage).deleteQuietly("private/path.pdf");
        assertThat(freezes.count()).isZero();
    }
}
