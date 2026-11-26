package pe.imperiogym.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.imperiogym.dto.AdminForms;
import pe.imperiogym.service.*;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final CoachService coaches;
    private final AdminService admin;
    private final ScheduleService schedules;
    private final PaymentService payments;

    public AdminController(
        CoachService coaches,
        AdminService admin,
        ScheduleService schedules,
        PaymentService payments
    ) {
        this.coaches = coaches;
        this.admin = admin;
        this.schedules = schedules;
        this.payments = payments;
    }

    @GetMapping({ "", "/" })
    String dashboard(Principal p, Model model) {
        var clients = admin.clients("");
        model.addAttribute("clientCount", clients.size());
        model.addAttribute(
            "activeCount",
            clients.stream().filter(AdminService.Client::active).count()
        );
        model.addAttribute("coachCount", coaches.activeCoaches().size());
        model.addAttribute(
            "scheduleCount",
            schedules
                .listSchedules(p.getName())
                .stream()
                .filter(s -> !s.cancelled && schedules.future(s))
                .count()
        );
        model.addAttribute("paymentReady", payments.ready());
        return "admin-dashboard";
    }

    @GetMapping("/coaches")
    String coaches(Model model) {
        model.addAttribute("coaches", coaches.coaches());
        return "admin-coaches";
    }

    @GetMapping("/coaches/nuevo")
    String newCoach(Model model) {
        model.addAttribute("coachForm", new AdminForms.CoachCreate("", "", "", "", "", ""));
        model.addAttribute("editing", false);
        return "coach-form";
    }

    @PostMapping("/coaches")
    String create(
        @Valid @ModelAttribute("coachForm") AdminForms.CoachCreate form,
        BindingResult errors,
        Principal p,
        Model model,
        RedirectAttributes flash
    ) {
        if (
            errors.getTarget() != null && !Objects.equals(form.password(), form.confirmPassword())
        ) errors.rejectValue("confirmPassword", "mismatch", "Las contraseñas no coinciden.");
        if (!errors.hasErrors()) try {
            coaches.create(p.getName(), form);
            flash.addFlashAttribute(
                "success",
                "Coach creado. Ya puede iniciar sesión y registrar su disponibilidad."
            );
            return "redirect:/admin/coaches";
        } catch (IllegalArgumentException e) {
            errors.reject("coach", e.getMessage());
        }
        model.addAttribute("editing", false);
        return "coach-form";
    }

    @GetMapping("/coaches/{id}/editar")
    String edit(@PathVariable UUID id, Model model) {
        var coach = coaches.coach(id);
        model.addAttribute("coachId", id);
        model.addAttribute("editing", true);
        model.addAttribute(
            "coachForm",
            new AdminForms.CoachEdit(
                coach.name,
                coach.email,
                coach.phone,
                coach.specialty,
                coach.enabled
            )
        );
        return "coach-form";
    }

    @PostMapping("/coaches/{id}/editar")
    String update(
        @PathVariable UUID id,
        @Valid @ModelAttribute("coachForm") AdminForms.CoachEdit form,
        BindingResult errors,
        Principal p,
        Model model,
        RedirectAttributes flash
    ) {
        if (!errors.hasErrors()) try {
            coaches.update(p.getName(), id, form);
            flash.addFlashAttribute("success", "Coach actualizado.");
            return "redirect:/admin/coaches";
        } catch (IllegalArgumentException e) {
            errors.reject("coach", e.getMessage());
        }
        model.addAttribute("coachId", id);
        model.addAttribute("editing", true);
        return "coach-form";
    }

    @PostMapping("/coaches/{id}/eliminar")
    String delete(@PathVariable UUID id, Principal p, RedirectAttributes flash) {
        try {
            coaches.delete(p.getName(), id);
            flash.addFlashAttribute(
                "success",
                "Coach eliminado del equipo. Su historial se conserva."
            );
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/coaches";
    }

    @GetMapping("/clientes")
    String clients(@RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute("q", q);
        model.addAttribute("clients", admin.clients(q));
        return "admin-clients";
    }

    @GetMapping("/pagos")
    String payments(Model model) {
        model.addAttribute("payments", admin.payments());
        model.addAttribute("paymentReady", payments.ready());
        return "admin-payments";
    }
}
