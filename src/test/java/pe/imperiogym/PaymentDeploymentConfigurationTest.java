package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import pe.imperiogym.config.PaymentDeploymentConfiguration;
import pe.imperiogym.service.MercadoPagoGateway;

class PaymentDeploymentConfigurationTest {

    final MercadoPagoGateway gateway = mock(MercadoPagoGateway.class);

    @Test
    void firstRenderDeployCanStartWithPaymentsDisabled() {
        var env = new MockEnvironment();
        env.setActiveProfiles("render");
        assertThatCode(() -> PaymentDeploymentConfiguration.validate(env, gateway)).doesNotThrowAnyException();
    }

    @Test
    void renderRejectsLocalProfilesAndSimulatorEvenWithoutRenderProfile() {
        for (String profile : new String[] {"local", "test", "payment-test"}) {
            var env = new MockEnvironment().withProperty("RENDER", "true");
            env.setActiveProfiles(profile);
            assertThatThrownBy(() -> PaymentDeploymentConfiguration.validate(env, gateway))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("perfiles");
        }
        var env = new MockEnvironment().withProperty("mercadopago.simulator", "true");
        env.setActiveProfiles("render");
        assertThatThrownBy(() -> PaymentDeploymentConfiguration.validate(env, gateway))
            .hasMessageContaining("SIMULATOR");
        env.withProperty("mercadopago.simulator-in-render", "true");
        assertThatCode(() -> PaymentDeploymentConfiguration.validate(env, gateway))
            .doesNotThrowAnyException();
    }

    @Test
    void simulatorRequiresLocalOrTestAndCannotMixWithProvider() {
        var env = new MockEnvironment().withProperty("mercadopago.simulator", "true");
        assertThatThrownBy(() -> PaymentDeploymentConfiguration.validate(env, gateway))
            .hasMessageContaining("SIMULATOR");
        env.setActiveProfiles("local", "payment-test");
        assertThatCode(() -> PaymentDeploymentConfiguration.validate(env, gateway)).doesNotThrowAnyException();
        env.withProperty("mercadopago.enabled", "true");
        assertThatThrownBy(() -> PaymentDeploymentConfiguration.validate(env, gateway))
            .hasMessageContaining("Desactiva");
    }

    @Test
    void enablingProviderRequiresCompleteConfigurationWithoutPrintingSecrets() {
        var env = new MockEnvironment().withProperty("mercadopago.enabled", "true")
            .withProperty("mercadopago.access-token", "private-test-token-value");
        env.setActiveProfiles("render");
        assertThatThrownBy(() -> PaymentDeploymentConfiguration.validate(env, gateway))
            .hasMessageContaining("MERCADOPAGO_ACCESS_TOKEN")
            .hasMessageNotContaining("private-test-token-value");
        when(gateway.ready()).thenReturn(true);
        assertThatCode(() -> PaymentDeploymentConfiguration.validate(env, gateway)).doesNotThrowAnyException();
    }
}
