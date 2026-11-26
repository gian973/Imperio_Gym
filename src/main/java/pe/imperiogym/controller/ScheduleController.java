package pe.imperiogym.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.imperiogym.dto.Forms;
import pe.imperiogym.model.*;
import pe.imperiogym.service.*;

@Controller
public class ScheduleController {

    private final ScheduleService schedules;
    private final CoachService coaches;
    private final PortalService portal;

    public ScheduleController(
        ScheduleService schedules,
        CoachService coaches,
        PortalService portal
    ) {
        this.schedules = schedules;
        this.coaches = coaches;
        this.portal = portal;
    }

    public record Row(ClassSchedule schedule, long reserved, boolean future) {}

    private void data(Principal p, Model model) {
        Member actor = coaches.actor(p.getName());
        var choices = actor.role.equals("ADMIN")
            ? coaches.activeCoaches()
            : List.of(coaches.coach(actor.id));
        model.addAttribute("coaches", choices);
        model.addAttribute(
            "windows",
            choices
                .stream()
                .flatMap(c -> coaches.availability(p.getName(), c.id).stream())
                .filter(a -> !a.date.isBefore(portal.today()))
                .toList()
        );
        model.addAttribute(
            "rows",
            schedules
                .listSchedules(p.getName())
                .stream()
                .map(s -> new Row(s, schedules.reserved(s.id), schedules.future(s)))
                .toList()
        );
    }

    @GetMapping("/gestion/horarios")
    String schedules(Principal p, Model model) {
        Member actor = coaches.actor(p.getName());
        model.addAttribute(
            "schedule",
            new Forms.Schedule(
                "",
                portal.today(),
                null,
                null,
                null,
                actor.role.equals("COACH") ? actor.id : null,
                "Sala principal"
            )
        );
        data(p, model);
        return "schedules";
    }

    @GetMapping("/gestion/horarios/{id}/editar")
    String edit(@PathVariable UUID id, Principal p, Model model) {
        ClassSchedule s = schedules.manageable(p.getName(), id);
        model.addAttribute(
            "schedule",
            new Forms.Schedule(
                s.name,
                s.date,
                s.horaInicio,
                s.horaFin,
                s.cupoMaximo,
                s.coach == null ? null : s.coach.id,
                s.room
            )
        );
        model.addAttribute("editingId", id);
        data(p, model);
        return "schedules";
    }

    @PostMapping("/gestion/horarios")
    String create(
        @Valid @ModelAttribute("schedule") Forms.Schedule form,
        BindingResult errors,
        Principal p,
        Model model,
        RedirectAttributes flash
    ) {
        return save(null, form, errors, p, model, flash);
    }

    @PostMapping("/gestion/horarios/{id}/editar")
    String update(
        @PathVariable UUID id,
        @Valid @ModelAttribute("schedule") Forms.Schedule form,
        BindingResult errors,
        Principal p,
        Model model,
        RedirectAttributes flash
    ) {
        schedules.manageable(p.getName(), id);
        return save(id, form, errors, p, model, flash);
    }

    private String save(
        UUID id,
        Forms.Schedule form,
        BindingResult errors,
        Principal p,
        Model model,
        RedirectAttributes flash
    ) {
        if (
            errors.getTarget() != null &&
            form.horaInicio() != null &&
            form.horaFin() != null &&
            !form.horaFin().isAfter(form.horaInicio())
        ) errors.rejectValue(
            "horaFin",
            "timeRange",
            "La hora de fin debe ser posterior a la hora de inicio."
        );
        if (!errors.hasErrors()) try {
            if (id == null) schedules.create(p.getName(), form);
            else schedules.update(p.getName(), id, form);
            flash.addFlashAttribute(
                "success",
                id == null ? "Clase programada." : "Horario actualizado."
            );
            return "redirect:/gestion/horarios";
        } catch (IllegalArgumentException e) {
            errors.reject("schedule", e.getMessage());
        }
        model.addAttribute("editingId", id);
        data(p, model);
        return "schedules";
    }

    @PostMapping("/gestion/horarios/{id}/cancelar")
    String cancel(@PathVariable UUID id, Principal p, RedirectAttributes flash) {
        try {
            schedules.cancel(p.getName(), id);
            flash.addFlashAttribute("success", "Clase cancelada. Se cancelaron sus reservas.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/gestion/horarios";
    }
}
