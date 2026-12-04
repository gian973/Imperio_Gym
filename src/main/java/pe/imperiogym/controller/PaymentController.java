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
    private final DemoPaymentCredentials credentials;

    public PaymentController(PaymentService payments, AdminService admin, DemoPaymentCredentials credentials) {
        this.payments = payments;
        this.admin = admin;
        this.credentials = credentials;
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
            return "redirect:" + payments.checkoutDestination(order);
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/cuenta";
        }
    }

    @GetMapping("/pagos/checkout/{id}")
    String checkoutView(@PathVariable UUID id,
        @RequestParam(required = false) String method, Principal p, Model model) {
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
        model.addAttribute("paymentMethod", DemoPaymentCredentials.supports(method) ? method : null);
        if (DemoPaymentCredentials.supports(method)) {
            model.addAttribute("demoCredentials", credentials.forMethod(method));
            model.addAttribute("paymentMethodLabel", switch (method) {
                case "yape" -> "Yape";
                case "plin" -> "Plin";
                case "credit" -> "Tarjeta de crédito";
                default -> "Tarjeta de débito";
            });
        }
        return "payment-checkout";
    }

    @PostMapping("/pagos/checkout/{id}")
    String resolveCheckout(
        @PathVariable UUID id,
        @RequestParam(required = false) String outcome,
        @RequestParam(required = false) String method,
        @RequestParam(required = false) String cardNumber,
        @RequestParam(required = false) String cardHolder,
        @RequestParam(required = false) String expiry,
        @RequestParam(required = false) String cvv,
        @RequestParam(required = false) String phone,
        @RequestParam(required = false) String code,
        Principal p,
        RedirectAttributes flash
    ) {
        if (!payments.simulatorMode()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        payments.own(p.getName(), id);
        String resolvedOutcome;
        try {
            if (!"cancel".equals(outcome) &&
                !DemoPaymentCredentials.supports(method)) {
                throw new IllegalArgumentException("Selecciona un método de pago para continuar.");
            }
            resolvedOutcome = "cancel".equals(outcome)
                ? "failed"
                : credentials.resolve(method, cardNumber, cardHolder, expiry, cvv, phone, code);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/pagos/checkout/" + id +
                (DemoPaymentCredentials.supports(method)
                    ? "?method=" + method : "");
        }
        try {
            PaymentOrder updated = payments.simulatePayment(p.getName(), id, resolvedOutcome,
                DemoPaymentCredentials.supports(method) ? method : null);
            if ("PAGADA".equals(updated.status)) {
                flash.addFlashAttribute(
                    "success",
                    "Pago de prueba aprobado. Tu membresía local está activa. No se realizó ningún cobro real."
                );
            } else if ("CANCELADA".equals(updated.status)) {
                flash.addFlashAttribute(
                    "error",
                    "cancel".equals(outcome)
                        ? "Pago de prueba cancelado. No se realizó ningún cobro ni se activó una membresía."
                        : "Pago de prueba rechazado. No se realizó ningún cobro ni se activó una membresía."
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

    @GetMapping("/pagos/{id}/boleta")
    String receipt(@PathVariable UUID id, Principal p, Model model) {
        PaymentOrder order = payments.own(p.getName(), id);
        if (!"PAGADA".equals(order.status) || order.paidAt == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("order", order);
        model.addAttribute("receipt", ReceiptSupport.from(order));
        return "payment-receipt-page";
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
