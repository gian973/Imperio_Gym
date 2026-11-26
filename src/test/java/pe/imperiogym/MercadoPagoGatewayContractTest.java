package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import pe.imperiogym.service.MercadoPagoGateway;

class MercadoPagoGatewayContractTest {

    final ObjectMapper mapper = new ObjectMapper();

    MercadoPagoGateway gateway(boolean enabled) {
        return new MercadoPagoGateway(
            enabled,
            "test-token",
            "test-secret",
            "https://gym.example.test",
            "123",
            "456",
            mapper
        );
    }

    @Test
    void checkoutAcceptsOnlyTheOfficialPeruvianOrderUrl() {
        var body = mapper.createObjectNode().put("id", "ORDTST123ABC");
        body.put(
            "checkout_url",
            "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST123ABC"
        );
        assertThat(gateway(true).checkoutUrl(body)).contains("order_id=ORDTST123ABC");
        for (String url : new String[] {
            "https://attacker.test/checkout/v1/redirect?order_id=ORDTST123ABC",
            "javascript:alert(1)",
            "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=OTHER",
            "http://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST123ABC",
        }) {
            body.put("checkout_url", url);
            assertThatThrownBy(() -> gateway(true).checkoutUrl(body)).isInstanceOf(
                IllegalStateException.class
            );
        }
    }

    @Test
    void configurationIsDisabledUntilExplicitlyEnabledAndComplete() {
        assertThat(gateway(false).ready()).isFalse();
        assertThat(gateway(true).ready()).isTrue();
        assertThat(
            new MercadoPagoGateway(
                true,
                "",
                "secret",
                "https://gym.example.test",
                "123",
                "456",
                mapper
            ).ready()
        ).isFalse();
        assertThat(
            new MercadoPagoGateway(
                true,
                "token",
                "secret",
                "http://localhost:8080",
                "123",
                "456",
                mapper
            ).ready()
        ).isFalse();
    }
}
