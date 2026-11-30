package pe.imperiogym.controller;

import com.fasterxml.jackson.databind.JsonNode;
import java.security.Principal;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.imperiogym.model.PaymentOrder;
import pe.imperiogym.service.*;

@Controller
public class PaymentController {

    private final PaymentService payments;
    private final AdminService admin;

    public PaymentController(PaymentService payments, AdminService admin) {
        this.payments = payments;
        this.admin = admin;
    }

    @GetMapping("/pagos")
    String history(Principal p, Model model) {
        model.addAttribute("payments", admin.paymentsFor(p.getName()));
        return "payments";
    }

    @PostMapping("/pagos/iniciar/{id}")
    String checkout(@PathVariable UUID id, Principal p, RedirectAttributes flash) {
        try {
            PaymentOrder order = payments.checkout(p.getName(), id);
            if (
                payments.simulatorMode() &&
                order.checkoutUrl != null &&
                Set.of("CREADA", "PENDIENTE").contains(order.status)
            ) {
                return "redirect:/pagos/checkout/" + order.id;
            }
            return "redirect:/pagos/" + order.id;
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/cuenta";
        }
    }

    @GetMapping("/pagos/checkout/{id}")
    String checkoutView(@PathVariable UUID id, Principal p, Model model) {
        if (!payments.simulatorMode()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        PaymentOrder order = payments.own(p.getName(), id);
        if (
            order.providerId == null ||
            order.paidAt != null ||
            !Set.of("CREADA", "PENDIENTE").contains(order.status)
        ) {
            return "redirect:/pagos/" + order.id;
        }
        model.addAttribute("order", order);
        return "payment-checkout";
    }

    @PostMapping("/pagos/checkout/{id}")
    String resolveCheckout(
        @PathVariable UUID id,
        @RequestParam String outcome,
        Principal p,
        RedirectAttributes flash
    ) {
        try {
            PaymentOrder updated = payments.simulatePayment(p.getName(), id, outcome);
            if ("PAGADA".equals(updated.status)) {
                flash.addFlashAttribute(
                    "success",
                    "Pago verificado automáticamente con token HMAC-SHA256. Tu membresía y boleta electrónica ya están disponibles."
                );
            } else if ("CANCELADA".equals(updated.status)) {
                flash.addFlashAttribute(
                    "error",
                    "El pago no fue autorizado tras la verificación. La membresía no fue activada."
                );
            }
            return "redirect:/pagos/" + id;
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/pagos/" + id;
        }
    }

    @GetMapping("/pagos/{id}")
    String status(@PathVariable UUID id, Principal p, Model model) {
        // Redirect parameters never activate a membership. The webhook is authoritative.
        PaymentOrder order = payments.own(p.getName(), id);
        model.addAttribute("order", order);
        if ("PAGADA".equals(order.status)) {
            model.addAttribute("receipt", ReceiptSupport.from(order));
        }
        return "payment-status";
    }

    @GetMapping("/pagos/{id}/estado")
    @ResponseBody
    java.util.Map<String, String> state(@PathVariable UUID id, Principal p) {
        return java.util.Map.of("status", payments.own(p.getName(), id).status);
    }

    @PostMapping("/pagos/{id}/actualizar")
    String refresh(@PathVariable UUID id, Principal p, RedirectAttributes flash) {
        try {
            payments.refresh(p.getName(), id);
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/pagos/" + id;
    }

    @PostMapping("/webhooks/mercadopago")
    ResponseEntity<Void> webhook(
        @RequestParam("data.id") String id,
        @RequestHeader(value = "x-signature", required = false) String signature,
        @RequestHeader(value = "x-request-id", required = false) String requestId,
        @RequestBody JsonNode body
    ) {
        payments.notification(id, signature, requestId, body);
        return ResponseEntity.ok().build();
    }
}
