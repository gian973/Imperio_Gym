package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.service.DemoPaymentCredentials;
import pe.imperiogym.service.MercadoPagoGateway;

class DemoPaymentCredentialsTest {

    @Test
    void disabledSimulatorDoesNotSeedOrExposeCredentials() {
        var jdbc = mock(JdbcTemplate.class);
        var gateway = mock(MercadoPagoGateway.class);
        var credentials = new DemoPaymentCredentials(jdbc, gateway, Clock.systemUTC());
        credentials.run(null);
        assertThatThrownBy(() -> credentials.forMethod("yape")).isInstanceOf(
            ResponseStatusException.class
        );
        verifyNoInteractions(jdbc);
    }
}
