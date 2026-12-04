package pe.imperiogym.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import pe.imperiogym.model.*;
import pe.imperiogym.repository.*;

@Service
public class PaymentFulfillmentService {

    private final PaymentOrderRepository orders;
    private final IntentRepository intents;
    private final MembershipRepository memberships;
    private final ClassBookingRepository bookings;
    private final PortalService portal;
    private final MercadoPagoGateway gateway;
    private final OperationGuard guard;

    public PaymentFulfillmentService(
        PaymentOrderRepository orders,
        IntentRepository intents,
        MembershipRepository memberships,
        ClassBookingRepository bookings,
        PortalService portal,
        MercadoPagoGateway gateway,
        OperationGuard guard
    ) {
        this.orders = orders;
        this.intents = intents;
        this.memberships = memberships;
        this.bookings = bookings;
        this.portal = portal;
        this.gateway = gateway;
        this.guard = guard;
    }

    public PaymentOrder own(String email, UUID id) {
        Member member = portal.member(email);
        return orders
            .findById(id)
            .filter(o -> o.member.id.equals(member.id))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @Transactional
    public PaymentOrder prepare(String email, UUID id) {
        guard.lock();
        Member member = portal.member(email);
        if (!member.role.equals("MEMBER")) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        Optional<PaymentOrder> existing = orders.findById(id);
        if (existing.isPresent()) return own(email, id);
        PurchaseIntent intent = intents
            .findById(id)
            .filter(i -> i.member.id.equals(member.id))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        PaymentOrder order = new PaymentOrder();
        order.id = intent.id;
        order.member = intent.member;
        order.plan = intent.plan;
        order.amount = intent.amount;
        order.months = intent.months;
        order.kind = intent.kind;
        order.createdAt = portal.clock().instant();
        return orders.saveAndFlush(order);
    }

    @Transactional
    public void recordSimulationMethod(String email, UUID id, String method) {
        if (!gateway.simulatorMode()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        guard.lock();
        PaymentOrder order = own(email, id);
        if (order.paidAt == null && Set.of("CREADA", "PENDIENTE").contains(order.status)) {
            order.paymentMethod = method;
        }
    }

    public void verify(PaymentOrder order, JsonNode data) {
        try {
            if (
                !order.id.toString().equals(data.path("external_reference").asText()) ||
                !"online".equals(data.path("type").asText()) ||
                !"manual".equals(data.path("processing_mode").asText()) ||
                !"PEN".equals(data.path("currency").asText()) ||
                !gateway.sellerId().equals(data.path("user_id").asText()) ||
                !gateway
                    .applicationId()
                    .equals(data.path("integration_data").path("application_id").asText()) ||
                order.amount.compareTo(new BigDecimal(data.path("total_amount").asText())) != 0 ||
                !data.path("id").asText().matches("[A-Za-z0-9]{1,100}") ||
                (order.providerId != null && !order.providerId.equals(data.path("id").asText()))
            ) throw new IllegalArgumentException();
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "El pago no corresponde al pedido."
            );
        }
    }

    @Transactional
    public void attach(UUID id, JsonNode data, String checkoutUrl) {
        guard.lock();
        PaymentOrder order = orders.findById(id).orElseThrow();
        verify(order, data);
        order.providerId = data.path("id").asText();
        order.checkoutUrl = checkoutUrl;
        if (order.paidAt == null && order.status.equals("CREADA")) order.status = "PENDIENTE";
    }

    @Transactional
    public void reconcile(JsonNode data) {
        guard.lock();
        UUID id;
        try {
            id = UUID.fromString(data.path("external_reference").asText());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }
        PaymentOrder order = orders
            .findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        verify(order, data);
        order.providerId = data.path("id").asText();
        String status = data.path("status").asText(),
            detail = data.path("status_detail").asText();
        boolean refund =
            status.equals("refunded") ||
            detail.equals("partially_refunded") ||
            data.path("transactions").path("chargebacks").size() > 0;
        if (refund) {
            order.status = status.equals("refunded") ? "REEMBOLSADA" : "EN_REVISION";
            if (order.paidAt != null) {
                memberships.findByMemberId(order.member.id).ifPresent(m -> m.status = "SUSPENDIDA");
                bookings
                    .findByMemberIdOrderByCreatedAtDesc(order.member.id)
                    .stream()
                    .filter(b ->
                        LocalDateTime.of(b.schedule.date, b.schedule.horaInicio).isAfter(
                            LocalDateTime.now(portal.clock())
                        )
                    )
                    .forEach(b -> b.status = "CANCELADA");
            }
            return;
        }
        if (
            order.paidAt != null || Set.of("REEMBOLSADA", "EN_REVISION").contains(order.status)
        ) return;
        if (status.equals("processed") && detail.equals("accredited")) {
            BigDecimal paid;
            try {
                paid = new BigDecimal(data.path("total_paid_amount").asText());
            } catch (NumberFormatException e) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
            }
            if (paid.compareTo(order.amount) != 0) throw new ResponseStatusException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Importe acreditado incorrecto."
            );
            Membership m = memberships.findByMemberId(order.member.id).orElseGet(Membership::new);
            LocalDate start = m.endsOn != null && m.activeOn(portal.today())
                ? m.endsOn.plusDays(1)
                : portal.today();
            if (m.member == null || !m.activeOn(portal.today())) m.startsOn = start;
            m.member = order.member;
            m.plan = order.plan;
            m.endsOn = start.plusMonths(order.months).minusDays(1);
            m.status = "ACTIVA";
            memberships.save(m);
            order.paidAt = portal.clock().instant();
            order.status = "PAGADA";
            order.membershipStart = start;
            order.membershipEnd = m.endsOn;
            // The immutable payment order retains the fulfilled purchase snapshot.
            intents.findById(id).ifPresent(intents::delete);
        } else if (Set.of("failed", "canceled").contains(status)) {
            order.status = "CANCELADA";
            intents.findById(id).ifPresent(intents::delete);
        }
    }
}
