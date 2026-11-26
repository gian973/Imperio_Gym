package pe.imperiogym.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.imperiogym.dto.AdminForms;
import pe.imperiogym.service.*;

@Controller
public class CoachController {

    private final CoachService coaches;
    private final PortalService portal;
    private final ScheduleService schedules;

    public CoachController(CoachService coaches, PortalService portal, ScheduleService schedules) {
        this.coaches = coaches;
        this.portal = portal;
        this.schedules = schedules;
    }

    @GetMapping("/coach")
    String agenda(Principal p, Model model) {
        model.addAttribute("schedules", schedules.listSchedules(p.getName()));
        return "coach-agenda";
    }

    @GetMapping("/coach/disponibilidad")
    String ownAvailability(Principal p) {
        return "redirect:/gestion/coaches/" + portal.member(p.getName()).id + "/disponibilidad";
    }

    private void data(Principal p, UUID id, Model model) {
        model.addAttribute("coach", coaches.coach(id));
        model.addAttribute("availability", coaches.availability(p.getName(), id));
    }

    @GetMapping("/gestion/coaches/{id}/disponibilidad")
    String availability(@PathVariable UUID id, Principal p, Model model) {
        data(p, id, model);
        model.addAttribute(
            "availabilityForm",
            new AdminForms.Availability(portal.today(), null, null)
        );
        return "coach-availability";
    }

    @PostMapping("/gestion/coaches/{id}/disponibilidad")
    String add(
        @PathVariable UUID id,
        @Valid @ModelAttribute("availabilityForm") AdminForms.Availability form,
        BindingResult errors,
        Principal p,
        Model model,
        RedirectAttributes flash
    ) {
        coaches.authorize(p.getName(), id);
        if (!errors.hasErrors()) try {
            coaches.addAvailability(p.getName(), id, form);
            flash.addFlashAttribute("success", "Disponibilidad registrada.");
            return "redirect:/gestion/coaches/" + id + "/disponibilidad";
        } catch (IllegalArgumentException e) {
            errors.reject("availability", e.getMessage());
        }
        data(p, id, model);
        return "coach-availability";
    }

    @PostMapping("/gestion/coaches/{id}/disponibilidad/{block}/eliminar")
    String remove(
        @PathVariable UUID id,
        @PathVariable UUID block,
        Principal p,
        RedirectAttributes flash
    ) {
        try {
            coaches.removeAvailability(p.getName(), id, block);
            flash.addFlashAttribute("success", "Bloque eliminado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestion/coaches/" + id + "/disponibilidad";
    }

    @GetMapping("/gestion/horarios/{id}/clientes")
    String roster(@PathVariable UUID id, Principal p, Model model) {
        model.addAttribute("classSchedule", schedules.manageable(p.getName(), id));
        model.addAttribute("bookings", schedules.roster(p.getName(), id));
        return "class-roster";
    }
}
