package pe.imperiogym.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.model.PaymentOrder;

@Service
public class MercadoPagoGateway {

    private record SimulatedOrder(
        String id,
        UUID externalReference,
        String amount,
        String status,
        String statusDetail
    ) {}

    private final String token, secret, baseUrl, sellerId, applicationId;
    private final boolean enabled, simulator;
    private final String effectiveSecret, effectiveSellerId, effectiveApplicationId;
    private final ObjectMapper mapper;
    private final ConcurrentMap<String, SimulatedOrder> simulatedOrders =
        new ConcurrentHashMap<>();
    private final HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    public MercadoPagoGateway(
        boolean enabled,
        String token,
        String secret,
        String baseUrl,
        String sellerId,
        String applicationId,
        ObjectMapper mapper
    ) {
        this(enabled, false, token, secret, baseUrl, sellerId, applicationId, mapper);
    }

    @Autowired
    public MercadoPagoGateway(
        @Value("${mercadopago.enabled:false}") boolean enabled,
        @Value("${mercadopago.simulator:false}") boolean simulator,
        @Value("${mercadopago.access-token:}") String token,
        @Value("${mercadopago.webhook-secret:}") String secret,
        @Value("${mercadopago.public-base-url:}") String baseUrl,
        @Value("${mercadopago.seller-id:}") String sellerId,
        @Value("${mercadopago.application-id:}") String applicationId,
        ObjectMapper mapper
    ) {
        this.enabled = enabled;
        this.simulator = simulator;
        this.token = token;
        this.secret = secret;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.sellerId = sellerId;
        this.applicationId = applicationId;
        this.mapper = mapper;
        if (!enabled && simulator) {
            this.effectiveSecret = secret.isBlank() ? "sim-" + UUID.randomUUID() : secret;
            this.effectiveSellerId = sellerId.matches("[0-9]+") ? sellerId : "9990001";
            this.effectiveApplicationId = applicationId.matches("[0-9]+")
                ? applicationId
                : "9990002";
        } else {
            this.effectiveSecret = secret;
            this.effectiveSellerId = sellerId;
            this.effectiveApplicationId = applicationId;
        }
    }

    public boolean simulatorMode() {
        return !enabled && simulator;
    }

    public boolean ready() {
        if (simulatorMode()) return true;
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
                uri.getQuery() == null &&
                uri.getFragment() == null &&
                uri.getPath().isEmpty()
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
        return effectiveSecret;
    }

    public String sellerId() {
        return effectiveSellerId;
    }

    public String applicationId() {
        return effectiveApplicationId;
    }

    public JsonNode createOrder(PaymentOrder order) {
        configured();
        if (simulatorMode()) {
            String providerId = order.providerId != null
                ? order.providerId
                : simulatedProviderId(order.id);
            SimulatedOrder sim = simulatedOrders.computeIfAbsent(providerId, ignored ->
                new SimulatedOrder(
                    providerId,
                    order.id,
                    order.amount.toPlainString(),
                    "created",
                    "created"
                )
            );
            return simulatedJson(sim);
        }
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
        if (simulatorMode()) {
            SimulatedOrder sim = simulatedOrders.get(id);
            if (sim == null) throw new IllegalStateException(
                "La orden aún sigue pendiente de confirmación en la pasarela."
            );
            return simulatedJson(sim);
        }
        return send(
            HttpRequest.newBuilder(URI.create("https://api.mercadopago.com/v1/orders/" + id)).GET()
        );
    }

    public void resolveSimulatedOrder(PaymentOrder order, String outcome) {
        if (!simulatorMode()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String status;
        String detail;
        if ("approved".equals(outcome)) {
            status = "processed";
            detail = "accredited";
        } else if ("failed".equals(outcome)) {
            status = "failed";
            detail = "rejected";
        } else {
            throw new IllegalArgumentException("Resultado de simulación no válido.");
        }
        String providerId = order.providerId != null
            ? order.providerId
            : simulatedProviderId(order.id);
        simulatedOrders.put(
            providerId,
            new SimulatedOrder(
                providerId,
                order.id,
                order.amount.toPlainString(),
                status,
                detail
            )
        );
    }

    public JsonNode webhookNotificationBody(String providerId) {
        ObjectNode root = mapper.createObjectNode();
        root.put("type", "order");
        root.putObject("data").put("id", providerId);
        return root;
    }

    private String simulatedProviderId(UUID orderId) {
        return "MP" + orderId.toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private ObjectNode simulatedJson(SimulatedOrder sim) {
        ObjectNode root = mapper.createObjectNode();
        root.put("id", sim.id());
        root.put("external_reference", sim.externalReference().toString());
        root.put("type", "online");
        root.put("processing_mode", "manual");
        root.put("currency", "PEN");
        root.put("user_id", effectiveSellerId);
        root.putObject("integration_data").put("application_id", effectiveApplicationId);
        root.put("total_amount", sim.amount());
        root.put("total_paid_amount", "processed".equals(sim.status()) ? sim.amount() : "0.00");
        root.put("status", sim.status());
        root.put("status_detail", sim.statusDetail());
        root.put("checkout_url", "/pagos/checkout/" + sim.externalReference());
        return root;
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
        if (simulatorMode()) {
            String expected = "/pagos/checkout/" + data.path("external_reference").asText();
            String actual = data.path("checkout_url").asText();
            if (!Objects.equals(expected, actual)) throw new IllegalStateException(
                "La pasarela devolvió un enlace de pago inesperado."
            );
            return actual;
        }
        try {
            URI uri = URI.create(data.path("checkout_url").asText());
            if (
                !"https".equals(uri.getScheme()) ||
                !"www.mercadopago.com.pe".equals(uri.getHost()) ||
                uri.getUserInfo() != null ||
                uri.getFragment() != null ||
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
