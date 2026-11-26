package pe.imperiogym.controller;

import com.fasterxml.jackson.databind.JsonNode;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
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
            return "redirect:/pagos/" + payments.checkout(p.getName(), id).id;
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/cuenta";
        }
    }

    @GetMapping("/pagos/{id}")
    String status(@PathVariable UUID id, Principal p, Model model) {
        // Redirect parameters never activate a membership. The webhook is authoritative.
        model.addAttribute("order", payments.own(p.getName(), id));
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
