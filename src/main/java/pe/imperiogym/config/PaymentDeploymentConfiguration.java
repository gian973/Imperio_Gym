package pe.imperiogym.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import pe.imperiogym.service.MercadoPagoGateway;

@Configuration(proxyBeanMethods = false)
public class PaymentDeploymentConfiguration {

    @Bean
    InitializingBean validatePaymentDeployment(Environment environment, MercadoPagoGateway gateway) {
        return () -> validate(environment, gateway);
    }

    public static void validate(Environment environment, MercadoPagoGateway gateway) {
        boolean hosted = environment.acceptsProfiles(Profiles.of("render")) ||
            "true".equalsIgnoreCase(environment.getProperty("RENDER"));
        boolean local = environment.acceptsProfiles(Profiles.of("local", "test", "supabase-local"));
        boolean simulator = environment.getProperty("mercadopago.simulator", Boolean.class, false);
        boolean simulatorInRender = environment.getProperty(
            "mercadopago.simulator-in-render",
            Boolean.class,
            false
        );
        boolean enabled = environment.getProperty("mercadopago.enabled", Boolean.class, false);
        if (hosted && environment.acceptsProfiles(Profiles.of("local", "test", "payment-test", "supabase-local"))) {
            throw new IllegalStateException("Render no admite los perfiles local, test ni payment-test.");
        }
        if (simulator && enabled) {
            throw new IllegalStateException("Desactiva MERCADOPAGO_SIMULATOR antes de habilitar Mercado Pago.");
        }
        if (simulator && ((hosted && !simulatorInRender) || (!hosted && !local))) {
            throw new IllegalStateException("MERCADOPAGO_SIMULATOR solo se permite en local o test.");
        }
        if (enabled && !gateway.ready()) {
            throw new IllegalStateException(
                "Configuración incompleta de Mercado Pago. Revisa MERCADOPAGO_ACCESS_TOKEN, " +
                "MERCADOPAGO_WEBHOOK_SECRET, MERCADOPAGO_SELLER_ID, MERCADOPAGO_APPLICATION_ID " +
                "y PUBLIC_BASE_URL (o RENDER_EXTERNAL_URL): se requiere una URL base HTTPS sin ruta."
            );
        }
    }
}
