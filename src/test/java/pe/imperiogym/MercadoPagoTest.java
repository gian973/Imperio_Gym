package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;
import pe.imperiogym.service.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MercadoPagoTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    MemberRepository members;

    @Autowired
    MembershipRepository memberships;

    @Autowired
    PaymentOrderRepository orders;

    @Autowired
    PortalService portal;

    @Autowired
    PaymentFulfillmentService fulfillment;

    @Autowired
    PaymentService payments;

    @MockitoBean
    MercadoPagoGateway gateway;

    Member member;
    PurchaseIntent intent;

    @BeforeEach
    void setup() {
        clean();
        member = members.saveAndFlush(new Member("Pago test", "payer@example.test", "unused"));
        intent = portal.purchase(member.id, "monthly", "COMPRA");
        when(gateway.ready()).thenReturn(true);
        when(gateway.webhookSecret()).thenReturn("test-webhook-secret");
        when(gateway.sellerId()).thenReturn("123");
        when(gateway.applicationId()).thenReturn("456");
    }

    void clean() {
        for (String t : List.of(
            "class_bookings",
            "payment_orders",
            "coach_availability",
            "class_schedules",
            "freeze_requests",
            "purchase_intents",
            "memberships",
            "members"
        ))
            jdbc.update("DELETE FROM gym." + t);
    }

    @AfterEach
    void teardown() {
        clean();
    }

    ObjectNode data(UUID reference, String status, String detail) {
        ObjectNode json = mapper.createObjectNode();
        json.put("id", "ORDTST123ABC");
        json.put("external_reference", reference.toString());
        json.put("type", "online");
        json.put("processing_mode", "manual");
        json.put("currency", "PEN");
        json.put("user_id", "123");
        json.putObject("integration_data").put("application_id", "456");
        json.put("total_amount", intent.amount.toPlainString());
        json.put("total_paid_amount", intent.amount.toPlainString());
        json.put("status", status);
        json.put("status_detail", detail);
        return json;
    }

    String signature(String id, String requestId) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(
            new SecretKeySpec("test-webhook-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256")
        );
        String ts = "1795670000000";
        String manifest =
            "id:" + id.toLowerCase(Locale.ROOT) + ";request-id:" + requestId + ";ts:" + ts + ";";
        return (
            "ts=" +
            ts +
            ",v1=" +
            HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)))
        );
    }

    String body(String id) throws Exception {
        return mapper.writeValueAsString(Map.of("type", "order", "data", Map.of("id", id)));
    }

    @Test
    void officialCheckoutRedirectsDirectlyFromPurchaseSummaryAndAccount() throws Exception {
        when(gateway.createOrder(any())).thenReturn(data(intent.id, "created", "created"));
        String checkout = "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST123ABC";
        when(gateway.checkoutUrl(any())).thenReturn(checkout);
        var session = new org.springframework.mock.web.MockHttpSession();
        session.setAttribute("selectedPlan", "monthly");
        mvc.perform(post("/compras").session(session).with(csrf())
            .with(user(member.email).roles("MEMBER"))).andExpect(redirectedUrl(checkout));
        mvc.perform(post("/pagos/iniciar/" + intent.id).with(csrf())
            .with(user(member.email).roles("MEMBER"))).andExpect(redirectedUrl(checkout));
        verify(gateway, times(1)).createOrder(any());
        assertThat(memberships.count()).isZero();
        mvc.perform(get("/pagos/checkout/" + intent.id).with(user(member.email).roles("MEMBER")))
            .andExpect(status().isNotFound());
        mvc.perform(post("/pagos/checkout/" + intent.id).with(csrf())
            .with(user(member.email).roles("MEMBER"))).andExpect(status().isNotFound());
    }

    @Test
    void invalidSignaturesDoNotCallProvider() throws Exception {
        mvc
            .perform(
                post("/webhooks/mercadopago")
                    .param("data.id", "ORDTST123ABC")
                    .contentType("application/json")
                    .content(body("ORDTST123ABC"))
            )
            .andExpect(status().isUnauthorized());
        verify(gateway, never()).getOrder(anyString());
        assertThat(memberships.count()).isZero();
    }

    @Test
    void signedWebhookActivatesExactlyOnceAndRedirectDoesNotActivate() throws Exception {
        fulfillment.prepare(member.email, intent.id);
        mvc
            .perform(
                get("/pagos/" + intent.id)
                    .param("status", "approved")
                    .with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().isOk());
        assertThat(memberships.count()).isZero();
        when(gateway.getOrder("ORDTST123ABC")).thenReturn(
            data(intent.id, "processed", "accredited")
        );
        for (int i = 0; i < 2; i++) mvc
            .perform(
                post("/webhooks/mercadopago")
                    .param("data.id", "ORDTST123ABC")
                    .header("x-request-id", "request-1")
                    .header("x-signature", signature("ORDTST123ABC", "request-1"))
                    .contentType("application/json")
                    .content(body("ORDTST123ABC"))
            )
            .andExpect(status().isOk());
        Membership m = memberships.findByMemberId(member.id).orElseThrow();
        assertThat(m.activeOn(portal.today())).isTrue();
        assertThat(m.endsOn).isEqualTo(portal.today().plusMonths(1).minusDays(1));
        assertThat(orders.findById(intent.id).orElseThrow().status).isEqualTo("PAGADA");
    }

    @Test
    void wrongAmountsCurrencySellerAndReferenceAreRejected() {
        fulfillment.prepare(member.email, intent.id);
        for (String field : List.of(
            "total_amount",
            "total_paid_amount",
            "currency",
            "user_id",
            "external_reference"
        )) {
            ObjectNode json = data(intent.id, "processed", "accredited");
            json.put(field, field.contains("amount") ? "0.01" : "incorrect");
            assertThatThrownBy(() -> fulfillment.reconcile(json)).isInstanceOf(
                org.springframework.web.server.ResponseStatusException.class
            );
        }
        assertThat(memberships.count()).isZero();
    }

    @Test
    void checkoutUsesPersistedSnapshotAndDoesNotGrantAccess() throws Exception {
        ObjectNode response = data(intent.id, "created", "created");
        when(gateway.createOrder(any())).thenReturn(response);
        when(gateway.checkoutUrl(response)).thenReturn(
            "https://www.mercadopago.com.pe/checkout/v1/redirect?order_id=ORDTST123ABC"
        );
        var first = payments.checkout(member.email, intent.id);
        payments.checkout(member.email, intent.id);
        assertThat(first.amount).isEqualByComparingTo("89.99");
        verify(gateway, times(1)).createOrder(any());
        assertThat(memberships.count()).isZero();
        Member other = members.saveAndFlush(
            new Member("Otra", "other.payment@example.test", "unused")
        );
        mvc
            .perform(get("/pagos/" + intent.id).with(user(other.email).roles("MEMBER")))
            .andExpect(status().isNotFound());
    }

    @Test
    void pendingPaymentsDoNotActivateAndRenewalsExtendOnlyOnce() {
        fulfillment.prepare(member.email, intent.id);
        fulfillment.reconcile(data(intent.id, "processing", "in_process"));
        assertThat(memberships.count()).isZero();
        fulfillment.reconcile(data(intent.id, "processed", "accredited"));
        PurchaseIntent renewal = portal.purchase(member.id, "monthly", "RENOVACION");
        fulfillment.prepare(member.email, renewal.id);
        ObjectNode paid = data(renewal.id, "processed", "accredited");
        paid.put("id", "ORDTST456DEF");
        fulfillment.reconcile(paid);
        fulfillment.reconcile(paid);
        assertThat(memberships.findByMemberId(member.id).orElseThrow().endsOn).isEqualTo(
            portal.today().plusMonths(2).minusDays(1)
        );
    }

    @Test
    void refundsSuspendMembershipAndCannotReactivateByReplay() {
        fulfillment.prepare(member.email, intent.id);
        fulfillment.reconcile(data(intent.id, "processed", "accredited"));
        fulfillment.reconcile(data(intent.id, "refunded", "refunded"));
        fulfillment.reconcile(data(intent.id, "processed", "accredited"));
        assertThat(memberships.findByMemberId(member.id).orElseThrow().status).isEqualTo(
            "SUSPENDIDA"
        );
        assertThat(orders.findById(intent.id).orElseThrow().status).isEqualTo("REEMBOLSADA");
    }
}
