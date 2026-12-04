package pe.imperiogym;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;
import pe.imperiogym.service.PortalService;
import pe.imperiogym.service.ReceiptSupport;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "mercadopago.simulator=true")
class PaymentSimulatorTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MemberRepository members;

    @Autowired
    MembershipRepository memberships;

    @Autowired
    PaymentOrderRepository orders;

    @Autowired
    IntentRepository intents;

    @Autowired
    PortalService portal;

    Member member;
    PurchaseIntent intent;

    @BeforeEach
    void setup() {
        clean();
        member = members.saveAndFlush(new Member("Socio Demo", "sim.member@example.test", "unused"));
        intent = portal.purchase(member.id, "monthly", "COMPRA");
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

    @Test
    void checkoutAndApprovedOutcomeActivateMembershipAndRenderPurchaseReceipt() throws Exception {
        String accountHtml = mvc
            .perform(get("/cuenta").with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        assertThat(accountHtml).contains("Pagar con tarjeta de prueba");
        assertThat(accountHtml.toLowerCase()).doesNotContain("simulador");

        mvc
            .perform(
                post("/pagos/iniciar/" + intent.id)
                    .with(csrf())
                    .with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/pagos/checkout/" + intent.id));

        String checkoutHtml = mvc
            .perform(
                get("/pagos/checkout/" + intent.id).with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        assertThat(checkoutHtml).contains("Elige tu método de pago", "Tarjeta de crédito", "Tarjeta de débito");
        assertThat(checkoutHtml).doesNotContain("5031 7557 3453 0604", "name=\"cardNumber\"");
        String cardHtml = mvc.perform(get("/pagos/checkout/" + intent.id)
            .param("method", "credit").with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(cardHtml).contains("Confirmar y pagar", "name=\"cardNumber\"");
        assertThat(cardHtml).contains("5031 7557 3453 0604", "Cargar pago aprobado", "Cargar pago rechazado");

        mvc
            .perform(
                post("/pagos/checkout/" + intent.id)
                    .param("cardNumber", "5031 7557 3453 0604")
                    .param("method", "credit")
                    .param("cardHolder", "APRO")
                    .param("expiry", "12/99")
                    .param("cvv", "123")
                    .with(csrf())
                    .with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/pagos/" + intent.id));

        PaymentOrder order = orders.findById(intent.id).orElseThrow();
        assertThat(order.status).isEqualTo("PAGADA");
        assertThat(order.providerId).startsWith("MP");
        Membership membership = memberships.findByMemberId(member.id).orElseThrow();
        assertThat(membership.activeOn(portal.today())).isTrue();
        assertThat(intents.findById(intent.id)).isEmpty();
        var originalEnd = membership.endsOn;
        mvc.perform(post("/pagos/checkout/" + intent.id)
            .param("method", "credit").param("cardNumber", "5031755734530604")
            .param("cardHolder", "APRO").param("expiry", "12/99").param("cvv", "123")
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(redirectedUrl("/pagos/" + intent.id));
        assertThat(memberships.findByMemberId(member.id).orElseThrow().endsOn).isEqualTo(originalEnd);

        String receiptHtml = mvc
            .perform(get("/pagos/" + intent.id).with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        assertThat(receiptHtml)
            .contains("BOLETA DE COMPRA")
            .contains("Socio Demo", member.email, "Plan mensual", "VÁLIDA HASTA")
            .contains(ReceiptSupport.seriesNumber(order.id))
            .contains("Subtotal")
            .contains("IGV incluido (18%)")
            .contains("76.26")
            .contains("13.73")
            .contains("89.99")
            .contains("SON: OCHENTA Y NUEVE CON 99/100 SOLES");
        assertThat(receiptHtml).doesNotContain("20601234567", "Código QR de verificación SUNAT");
        mvc.perform(get("/pagos/" + intent.id + "/boleta")
            .with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk()).andExpect(view().name("payment-receipt-page"));
        Member stranger = members.saveAndFlush(new Member("Otro", "receipt.other@example.test", "unused"));
        mvc.perform(get("/pagos/" + intent.id + "/boleta").with(user(stranger.email).roles("MEMBER")))
            .andExpect(status().isNotFound());

        var receipt = ReceiptSupport.from(order);
        assertThat(receipt.subtotal().add(receipt.igv())).isEqualByComparingTo(
            new BigDecimal("89.99")
        );
    }

    @Test
    void failedOutcomeCancelsOrderWithoutActivatingMembership() throws Exception {
        mvc
            .perform(
                post("/pagos/iniciar/" + intent.id)
                    .with(csrf())
                    .with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().is3xxRedirection());

        mvc
            .perform(
                post("/pagos/checkout/" + intent.id)
                    .param("cardNumber", "5031755734530604")
                    .param("method", "debit")
                    .param("cardHolder", "FUND")
                    .param("expiry", "12/99")
                    .param("cvv", "123")
                    .with(csrf())
                    .with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/pagos/" + intent.id));

        assertThat(orders.findById(intent.id).orElseThrow().status).isEqualTo("CANCELADA");
        assertThat(memberships.count()).isZero();
        mvc.perform(get("/pagos/" + intent.id + "/boleta").with(user(member.email).roles("MEMBER")))
            .andExpect(status().isNotFound());
        PurchaseIntent retry = portal.purchase(member.id, "monthly", "COMPRA");
        assertThat(retry.id).isNotEqualTo(intent.id);
        mvc.perform(post("/pagos/iniciar/" + retry.id)
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(redirectedUrl("/pagos/checkout/" + retry.id));
    }

    @Test
    void summaryContinuesDirectlyToMethodSelectionAndReusesPendingOrder() throws Exception {
        var session = new org.springframework.mock.web.MockHttpSession();
        session.setAttribute("selectedPlan", "monthly");
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/compras").session(session)
                .with(csrf()).with(user(member.email).roles("MEMBER")))
                .andExpect(redirectedUrl("/pagos/checkout/" + intent.id));
        }
        assertThat(orders.count()).isEqualTo(1);
        assertThat(memberships.count()).isZero();
        mvc.perform(get("/pagos/checkout/" + intent.id).param("method", "debit")
            .with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk()).andExpect(model().attribute("paymentMethod", "debit"));
    }

    @Test
    void paymentRequiresAValidMethodEvenWithAValidCard() throws Exception {
        mvc.perform(post("/pagos/iniciar/" + intent.id)
            .with(csrf()).with(user(member.email).roles("MEMBER")));
        mvc.perform(post("/pagos/checkout/" + intent.id)
            .param("method", "invalid").param("cardNumber", "5031755734530604")
            .param("cardHolder", "APRO").param("expiry", "12/99").param("cvv", "123")
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(redirectedUrl("/pagos/checkout/" + intent.id))
            .andExpect(flash().attributeExists("error"));
        assertThat(memberships.count()).isZero();
    }

    @Test
    void forgedApprovalAndInvalidCardDoNotActivateMembership() throws Exception {
        mvc.perform(post("/pagos/iniciar/" + intent.id)
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(status().is3xxRedirection());
        mvc.perform(post("/pagos/checkout/" + intent.id)
            .param("outcome", "approved")
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(redirectedUrl("/pagos/checkout/" + intent.id))
            .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/pagos/checkout/" + intent.id)
            .param("cardNumber", "4111111111111111")
            .param("method", "credit")
            .param("cardHolder", "APRO").param("expiry", "12/99").param("cvv", "123")
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(redirectedUrl("/pagos/checkout/" + intent.id + "?method=credit"));
        assertThat(orders.findById(intent.id).orElseThrow().paidAt).isNull();
        assertThat(memberships.count()).isZero();
    }

    @Test
    void cancelCheckoutDoesNotRequireCardDetailsOrActivateMembership() throws Exception {
        mvc.perform(post("/pagos/iniciar/" + intent.id)
            .with(csrf()).with(user(member.email).roles("MEMBER")));
        mvc.perform(post("/pagos/checkout/" + intent.id).param("outcome", "cancel")
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(redirectedUrl("/pagos/" + intent.id));
        assertThat(orders.findById(intent.id).orElseThrow().status).isEqualTo("CANCELADA");
        assertThat(memberships.count()).isZero();
    }

    @Test
    void invalidCvvAndExpiredCardDoNotResolvePayment() throws Exception {
        assertThatThrownBy(() -> pe.imperiogym.service.TestCardPayment.outcome(
            "5031755734530604", "APRO", "12/99", "999"
        )).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> pe.imperiogym.service.TestCardPayment.outcome(
            "5031755734530604", "APRO", "01/20", "123"
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void otherMemberCannotAccessOrResolveSomeoneElsesCheckoutOrder() throws Exception {
        mvc
            .perform(
                post("/pagos/iniciar/" + intent.id)
                    .with(csrf())
                    .with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().is3xxRedirection());

        Member other = members.saveAndFlush(new Member("Otro", "other.sim@example.test", "unused"));

        mvc
            .perform(
                get("/pagos/checkout/" + intent.id).with(user(other.email).roles("MEMBER"))
            )
            .andExpect(status().isNotFound());

        mvc
            .perform(
                post("/pagos/checkout/" + intent.id)
                    .param("outcome", "approved")
                    .with(csrf())
                    .with(user(other.email).roles("MEMBER"))
            )
            .andExpect(status().isNotFound());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "yape,900000001,111111,PAGADA", "yape,900000002,222222,CANCELADA",
        "plin,900000003,333333,PAGADA", "plin,900000004,444444,CANCELADA"
    })
    void walletCredentialsResolvePaymentAndRecordMethod(String method, String phone, String code,
        String expectedStatus) throws Exception {
        mvc.perform(post("/pagos/iniciar/" + intent.id)
            .with(csrf()).with(user(member.email).roles("MEMBER")));
        String html = mvc.perform(get("/pagos/checkout/" + intent.id).param("method", method)
            .with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("name=\"phone\"", "name=\"code\"", phone);
        assertThat(html).doesNotContain("name=\"cardNumber\"");
        mvc.perform(post("/pagos/checkout/" + intent.id).param("method", method)
            .param("phone", phone).param("code", code)
            .with(csrf()).with(user(member.email).roles("MEMBER")))
            .andExpect(redirectedUrl("/pagos/" + intent.id));
        PaymentOrder order = orders.findById(intent.id).orElseThrow();
        assertThat(order.status).isEqualTo(expectedStatus);
        assertThat(order.paymentMethod).isEqualTo(method);
        assertThat(memberships.count()).isEqualTo(expectedStatus.equals("PAGADA") ? 1 : 0);
        mvc.perform(get("/pagos/" + intent.id + "/boleta")
            .with(user(member.email).roles("MEMBER")))
            .andExpect(expectedStatus.equals("PAGADA") ? status().isOk() : status().isNotFound());
    }

    @Test
    void walletRequiresMatchingDatabaseCredentialsAndCsrf() throws Exception {
        mvc.perform(post("/pagos/iniciar/" + intent.id)
            .with(csrf()).with(user(member.email).roles("MEMBER")));
        for (String[] invalid : List.of(
            new String[]{"yape", "900000001", "000000"},
            new String[]{"plin", "900000001", "111111"},
            new String[]{"yape", "900000099", "111111"},
            new String[]{"yape", "900000001", "11111"}
        )) {
            mvc.perform(post("/pagos/checkout/" + intent.id).param("method", invalid[0])
                .param("phone", invalid[1]).param("code", invalid[2]).param("outcome", "approved")
                .with(csrf()).with(user(member.email).roles("MEMBER")))
                .andExpect(redirectedUrl("/pagos/checkout/" + intent.id + "?method=" + invalid[0]))
                .andExpect(flash().attributeExists("error"));
        }
        mvc.perform(post("/pagos/checkout/" + intent.id).param("method", "yape")
            .param("phone", "900000001").param("code", "111111")
            .with(user(member.email).roles("MEMBER"))).andExpect(status().isForbidden());
        assertThat(orders.findById(intent.id).orElseThrow().status).isEqualTo("PENDIENTE");
        assertThat(memberships.count()).isZero();
    }

    @Test
    void paymentOutcomeComesFromDatabaseInsteadOfSubmittedScenario() throws Exception {
        jdbc.update("UPDATE gym.demo_payment_credentials SET outcome='failed' WHERE id='yape-approved'");
        try {
            mvc.perform(post("/pagos/iniciar/" + intent.id)
                .with(csrf()).with(user(member.email).roles("MEMBER")));
            mvc.perform(post("/pagos/checkout/" + intent.id).param("method", "yape")
                .param("phone", "900000001").param("code", "111111").param("outcome", "approved")
                .with(csrf()).with(user(member.email).roles("MEMBER")))
                .andExpect(redirectedUrl("/pagos/" + intent.id));
            assertThat(orders.findById(intent.id).orElseThrow().status).isEqualTo("CANCELADA");
            assertThat(memberships.count()).isZero();
        } finally {
            jdbc.update("UPDATE gym.demo_payment_credentials SET outcome='approved' WHERE id='yape-approved'");
        }
    }
}
