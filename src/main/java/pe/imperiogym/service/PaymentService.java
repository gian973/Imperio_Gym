package pe.imperiogym.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.model.PaymentOrder;

@Service
public class PaymentService {

    private final MercadoPagoGateway gateway;
    private final PaymentFulfillmentService fulfillment;

    public PaymentService(MercadoPagoGateway gateway, PaymentFulfillmentService fulfillment) {
        this.gateway = gateway;
        this.fulfillment = fulfillment;
    }

    public boolean ready() {
        return gateway.ready();
    }

    public PaymentOrder own(String email, UUID id) {
        return fulfillment.own(email, id);
    }

    public PaymentOrder checkout(String email, UUID intentId) {
        gateway.configured();
        PaymentOrder order = fulfillment.prepare(email, intentId);
        if (
            order.paidAt != null ||
            order.checkoutUrl != null ||
            !Set.of("CREADA", "PENDIENTE").contains(order.status)
        ) return order;
        JsonNode response = gateway.createOrder(order);
        fulfillment.verify(order, response);
        fulfillment.attach(order.id, response, gateway.checkoutUrl(response));
        return fulfillment.own(email, order.id);
    }

    public void refresh(String email, UUID id) {
        PaymentOrder order = own(email, id);
        if (order.providerId != null) fulfillment.reconcile(gateway.getOrder(order.providerId));
    }

    public void notification(String id, String signature, String requestId, JsonNode body) {
        gateway.configured();
        verifySignature(id, signature, requestId);
        if (
            !body.path("data").path("id").asText().equalsIgnoreCase(id)
        ) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (!Set.of("order", "orders_v2").contains(body.path("type").asText())) return;
        JsonNode authoritative = gateway.getOrder(id);
        if (
            !id.equalsIgnoreCase(authoritative.path("id").asText())
        ) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        fulfillment.reconcile(authoritative);
    }

    public void verifySignature(String id, String signature, String requestId) {
        try {
            if (
                id == null ||
                !id.matches("[A-Za-z0-9]{1,100}") ||
                signature == null ||
                requestId == null ||
                !requestId.matches("[A-Za-z0-9-]{1,128}")
            ) throw new IllegalArgumentException();
            Map<String, String> parts = new HashMap<>();
            for (String pair : signature.split(",")) {
                String[] kv = pair.trim().split("=", 2);
                if (
                    kv.length != 2 || parts.put(kv[0], kv[1]) != null
                ) throw new IllegalArgumentException();
            }
            String ts = parts.get("ts"),
                v1 = parts.get("v1");
            if (
                ts == null ||
                !ts.matches("[0-9]{10,16}") ||
                v1 == null ||
                !v1.matches("[a-fA-F0-9]{64}")
            ) throw new IllegalArgumentException();
            String manifest =
                "id:" +
                id.toLowerCase(Locale.ROOT) +
                ";request-id:" +
                requestId +
                ";ts:" +
                ts +
                ";";
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(
                new SecretKeySpec(
                    gateway.webhookSecret().getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
                )
            );
            if (
                !MessageDigest.isEqual(
                    mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)),
                    HexFormat.of().parseHex(v1)
                )
            ) throw new IllegalArgumentException();
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }
}
