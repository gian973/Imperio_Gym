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
    void checkoutAndApprovedOutcomeActivateMembershipAndRenderSunatReceipt() throws Exception {
        String accountHtml = mvc
            .perform(get("/cuenta").with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        assertThat(accountHtml).contains("Pagar con Mercado Pago");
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
        assertThat(checkoutHtml).contains("Confirmar y pagar");
        assertThat(checkoutHtml.toLowerCase()).doesNotContain("simulador", "simular", "simulada");

        mvc
            .perform(
                post("/pagos/checkout/" + intent.id)
                    .param("outcome", "approved")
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

        String receiptHtml = mvc
            .perform(get("/pagos/" + intent.id).with(user(member.email).roles("MEMBER")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
        assertThat(receiptHtml)
            .contains("BOLETA DE VENTA ELECTRÓNICA")
            .contains("R.U.C. 20601234567")
            .contains(ReceiptSupport.seriesNumber(order.id))
            .contains("Op. Gravada")
            .contains("I.G.V. (18%)")
            .contains("76.26")
            .contains("13.73")
            .contains("89.99")
            .contains("SON: OCHENTA Y NUEVE CON 99/100 SOLES");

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
                    .param("outcome", "failed")
                    .with(csrf())
                    .with(user(member.email).roles("MEMBER"))
            )
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/pagos/" + intent.id));

        assertThat(orders.findById(intent.id).orElseThrow().status).isEqualTo("CANCELADA");
        assertThat(memberships.count()).isZero();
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
}
