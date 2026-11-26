package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import pe.imperiogym.service.StorageService;

@SpringBootTest(properties = { "SUPABASE_URL=", "SUPABASE_SERVICE_ROLE_KEY=" })
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LocalStartupTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    StorageService storage;

    @Test
    void localPortalStartsWithoutStorageCredentials() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("home"));

        var file = new MockMultipartFile(
            "document",
            "sustento.pdf",
            "application/pdf",
            "%PDF-1.7 test".getBytes(java.nio.charset.StandardCharsets.US_ASCII)
        );
        assertThatThrownBy(() -> storage.upload(UUID.randomUUID(), UUID.randomUUID(), file))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Puedes enviarla sin adjunto");
    }
}
