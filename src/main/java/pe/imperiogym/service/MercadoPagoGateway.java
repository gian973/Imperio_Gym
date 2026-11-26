package pe.imperiogym.service;

import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pe.imperiogym.model.PaymentOrder;

@Service
public class MercadoPagoGateway {

    private final String token, secret, baseUrl, sellerId, applicationId;
    private final boolean enabled;
    private final ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    public MercadoPagoGateway(
        @Value("${mercadopago.enabled:false}") boolean enabled,
        @Value("${mercadopago.access-token:}") String token,
        @Value("${mercadopago.webhook-secret:}") String secret,
        @Value("${mercadopago.public-base-url:}") String baseUrl,
        @Value("${mercadopago.seller-id:}") String sellerId,
        @Value("${mercadopago.application-id:}") String applicationId,
        ObjectMapper mapper
    ) {
        this.enabled = enabled;
        this.token = token;
        this.secret = secret;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.sellerId = sellerId;
        this.applicationId = applicationId;
        this.mapper = mapper;
    }

    public boolean ready() {
        try {
            URI uri = URI.create(baseUrl);
            return (
                enabled &&
                !token.isBlank() &&
                !secret.isBlank() &&
                sellerId.matches("[0-9]+") &&
                applicationId.matches("[0-9]+") &&
                "https".equals(uri.getScheme()) &&
                uri.getHost() != null &&
                uri.getUserInfo() == null &&
                uri.getQuery() == null
            );
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public void configured() {
        if (!ready()) throw new IllegalArgumentException(
            "Mercado Pago todavía no está configurado. No se realizó ningún cobro."
        );
    }

    public String webhookSecret() {
        return secret;
    }

    public String sellerId() {
        return sellerId;
    }

    public String applicationId() {
        return applicationId;
    }

    public JsonNode createOrder(PaymentOrder order) {
        configured();
        String back = baseUrl + "/pagos/" + order.id;
        Map<String, Object> payload = Map.of(
            "type",
            "online",
            "processing_mode",
            "manual",
            "total_amount",
            order.amount.toPlainString(),
            "external_reference",
            order.id.toString(),
            "expiration_time",
            "P1D",
            "payer",
            Map.of("email", order.member.email),
            "items",
            List.of(
                Map.of(
                    "title",
                    order.plan.name,
                    "quantity",
                    1,
                    "unit_price",
                    order.amount.toPlainString()
                )
            ),
            "config",
            Map.of(
                "online",
                Map.of(
                    "success_url",
                    back,
                    "failure_url",
                    back,
                    "pending_url",
                    back,
                    "auto_return",
                    "all"
                )
            )
        );
        try {
            return send(
                HttpRequest.newBuilder(URI.create("https://api.mercadopago.com/v1/orders"))
                    .header("X-Idempotency-Key", order.id.toString())
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(payload)))
            );
        } catch (java.io.IOException e) {
            throw new IllegalStateException(
                "No se pudo preparar el pago. Reintenta la misma operación."
            );
        }
    }

    public JsonNode getOrder(String id) {
        configured();
        if (id == null || !id.matches("[A-Za-z0-9]{1,100}")) throw new IllegalArgumentException(
            "Identificador de pago inválido."
        );
        return send(
            HttpRequest.newBuilder(URI.create("https://api.mercadopago.com/v1/orders/" + id)).GET()
        );
    }

    private JsonNode send(HttpRequest.Builder request) {
        try {
            HttpResponse<String> response = client.send(
                request
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
            if (
                response.statusCode() < 200 || response.statusCode() >= 300
            ) throw new IllegalStateException(
                "Mercado Pago no pudo completar la consulta. Reintenta la misma operación."
            );
            return mapper.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("La consulta de pago fue interrumpida.");
        } catch (java.io.IOException e) {
            throw new IllegalStateException(
                "No se pudo conectar con Mercado Pago. Reintenta la misma operación."
            );
        }
    }

    public String checkoutUrl(JsonNode data) {
        try {
            URI uri = URI.create(data.path("checkout_url").asText());
            if (
                !"https".equals(uri.getScheme()) ||
                !"www.mercadopago.com.pe".equals(uri.getHost()) ||
                uri.getUserInfo() != null ||
                uri.getPort() != -1 ||
                !"/checkout/v1/redirect".equals(uri.getPath()) ||
                !Objects.equals(uri.getRawQuery(), "order_id=" + data.path("id").asText())
            ) throw new IllegalArgumentException();
            return uri.toString();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Mercado Pago devolvió un enlace de pago inesperado.");
        }
    }
}
