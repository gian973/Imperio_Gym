package pe.imperiogym.controller;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.imperiogym.dto.Forms;
import pe.imperiogym.model.FreezeRequest;
import pe.imperiogym.model.Member;
import pe.imperiogym.service.PortalService;
import pe.imperiogym.service.PaymentService;

@Controller
public class PortalController {

    private final PortalService service;
    private final PaymentService payments;

    public PortalController(PortalService service, PaymentService payments) {
        this.service = service;
        this.payments = payments;
    }

    @GetMapping("/")
    String home(Model model) {
        model.addAttribute("plans", service.listPlans());
        return "home";
    }

    @GetMapping("/accesibilidad-privacidad")
    String accessibilityPrivacy() {
        return "accessibility-privacy";
    }

    @GetMapping("/seleccionar/{id}")
    String select(@PathVariable String id, HttpSession session, Principal principal) {
        service.plan(id);
        session.setAttribute("selectedPlan", id);
        session.setAttribute("purchaseKind", "COMPRA");
        return principal == null ? "redirect:/registro" : "redirect:/resumen";
    }

    @GetMapping("/login")
    String login(HttpSession session, Model model) {
        selected(session, model);
        return "login";
    }

    @GetMapping("/registro")
    String registration(HttpSession session, Model model) {
        model.addAttribute("registration", new Forms.Registration("", "", "", "", false));
        selected(session, model);
        return "register";
    }

    @PostMapping("/registro")
    String register(
        @Valid @ModelAttribute("registration") Forms.Registration form,
        BindingResult errors,
        HttpSession session,
        Model model,
        RedirectAttributes flash
    ) {
        if (
            errors.getTarget() != null && !Objects.equals(form.password(), form.confirmPassword())
        ) {
            errors.rejectValue("confirmPassword", "mismatch", "Las contraseñas no coinciden.");
        }
        if (!errors.hasErrors()) {
            try {
                service.register(form);
                flash.addFlashAttribute(
                    "success",
                    "Tu cuenta está lista. Inicia sesión para continuar con tu plan."
                );
                return "redirect:/login";
            } catch (IllegalArgumentException e) {
                errors.rejectValue("email", "registration", e.getMessage());
            } catch (DataIntegrityViolationException e) {
                errors.rejectValue(
                    "email",
                    "registration",
                    "No se pudo crear la cuenta con ese correo. Intenta iniciar sesión."
                );
            }
        }
        selected(session, model);
        return "register";
    }

    @GetMapping("/continuar")
    String resume(HttpSession session, Principal principal) {
        Member actor = service.member(principal.getName());
        if (actor.role.equals("ADMIN")) return "redirect:/admin";
        if (actor.role.equals("COACH")) return "redirect:/coach";
        return session.getAttribute("selectedPlan") != null
            ? "redirect:/resumen"
            : "redirect:/cuenta";
    }

    private void selected(HttpSession session, Model model) {
        if (session.getAttribute("selectedPlan") instanceof String id) model.addAttribute(
            "selected",
            service.plan(id)
        );
    }

    @GetMapping("/resumen")
    String summary(HttpSession session, Model model) {
        if (session.getAttribute("selectedPlan") == null) return "redirect:/#planes";
        selected(session, model);
        model.addAttribute(
            "kind",
            Objects.toString(session.getAttribute("purchaseKind"), "COMPRA")
        );
        return "summary";
    }

    @PostMapping("/compras")
    String purchase(HttpSession session, Principal principal, RedirectAttributes flash) {
        if (
            !(session.getAttribute("selectedPlan") instanceof String planId)
        ) return "redirect:/#planes";
        try {
            var intent = service.purchase(
                service.member(principal.getName()).id,
                planId,
                Objects.toString(session.getAttribute("purchaseKind"), "COMPRA")
            );
            if (payments.ready()) {
                var order = payments.checkout(principal.getName(), intent.id);
                return "redirect:" + payments.checkoutDestination(order);
            }
            flash.addFlashAttribute(
                "success",
                "Solicitud registrada: PENDIENTE_DE_PAGO. Continúa al pago desde Mi cuenta cuando esté habilitado. La membresía se actualiza después de verificar la acreditación."
            );
        } catch (IllegalArgumentException | IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/cuenta";
    }

    @GetMapping("/cuenta")
    String account(Principal principal, Model model) {
        Member member = service.member(principal.getName());
        var membership = service.membershipFor(member.id);
        membership.ifPresent(m -> {
            model.addAttribute("membership", m);
            model.addAttribute("membershipActive", m.activeOn(service.today()));
            model.addAttribute(
                "daysRemaining",
                Math.max(0, ChronoUnit.DAYS.between(service.today(), m.endsOn))
            );
        });
        model.addAttribute("intents", service.intentsFor(member.id));
        return "account";
    }

    @GetMapping("/renovar")
    String renewal(Model model, Principal principal) {
        model.addAttribute(
            "hasMembership",
            service.membershipFor(service.member(principal.getName()).id).isPresent()
        );
        model.addAttribute("plans", service.listPlans());
        return "renewal";
    }

    @PostMapping("/renovar")
    String renewalSelect(@RequestParam String planId, HttpSession session) {
        service.plan(planId);
        session.setAttribute("selectedPlan", planId);
        session.setAttribute("purchaseKind", "RENOVACION");
        return "redirect:/resumen";
    }

    private void requestData(Principal principal, Model model) {
        UUID id = service.member(principal.getName()).id;
        model.addAttribute("requests", service.requestsFor(id));
        var m = service.membershipFor(id).filter(x -> x.activeOn(service.today()));
        model.addAttribute("canFreeze", m.isPresent());
        m.ifPresent(x -> model.addAttribute("maxDate", x.endsOn));
    }

    @GetMapping("/solicitudes")
    String requests(Principal principal, Model model) {
        model.addAttribute("freeze", new Forms.Freeze("Salud", null, null, ""));
        requestData(principal, model);
        return "requests";
    }

    @PostMapping("/solicitudes")
    String freeze(
        @Valid @ModelAttribute("freeze") Forms.Freeze form,
        BindingResult errors,
        @RequestParam(required = false) MultipartFile document,
        Principal principal,
        Model model,
        RedirectAttributes flash
    ) {
        if (!errors.hasErrors()) {
            try {
                service.freeze(service.member(principal.getName()).id, form, document);
                flash.addFlashAttribute(
                    "success",
                    "Solicitud enviada para revisión. El envío no implica aprobación ni modifica tu vigencia."
                );
                return "redirect:/solicitudes";
            } catch (IllegalArgumentException e) {
                errors.reject("freeze", e.getMessage());
            }
        }
        requestData(principal, model);
        return "requests";
    }

    @GetMapping("/solicitudes/{id}/documento")
    ResponseEntity<byte[]> document(@PathVariable UUID id, Principal principal) {
        FreezeRequest r = service.ownRequest(id, service.member(principal.getName()).id);
        if (r.filePath == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(r.fileType))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + r.fileName + "\"")
            .body(service.downloadDocument(r.filePath));
    }

    @GetMapping("/preferencias")
    String preferences(Principal principal, Model model) {
        Member m = service.member(principal.getName());
        model.addAttribute(
            "preferences",
            new Forms.Preferences(m.whatsapp, m.phone, m.notice7, m.notice1)
        );
        return "preferences";
    }

    @PostMapping("/preferencias")
    String preferencesSave(
        @Valid @ModelAttribute("preferences") Forms.Preferences form,
        BindingResult errors,
        Principal principal,
        RedirectAttributes flash
    ) {
        if (!errors.hasErrors()) {
            try {
                service.preferences(service.member(principal.getName()).id, form);
                flash.addFlashAttribute(
                    "success",
                    "Preferencias guardadas. WhatsApp está pendiente de integración; no se enviaron mensajes."
                );
                return "redirect:/preferencias";
            } catch (IllegalArgumentException e) {
                errors.reject("preferences", e.getMessage());
            }
        }
        return "preferences";
    }
}
