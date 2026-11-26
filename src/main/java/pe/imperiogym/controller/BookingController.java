package pe.imperiogym.controller;

import java.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.imperiogym.service.BookingService;

@Controller
public class BookingController {

    private final BookingService bookings;

    public BookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @GetMapping("/clases")
    String classes(Principal p, Model model) {
        model.addAttribute("classes", bookings.available(p.getName()));
        model.addAttribute("bookings", bookings.mine(p.getName()));
        return "classes";
    }

    @PostMapping("/clases/{id}/reservar")
    String reserve(@PathVariable UUID id, Principal p, RedirectAttributes flash) {
        try {
            bookings.reserve(p.getName(), id);
            flash.addFlashAttribute("success", "Tu reserva está confirmada.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/clases";
    }

    @PostMapping("/clases/reservas/{id}/cancelar")
    String cancel(@PathVariable UUID id, Principal p, RedirectAttributes flash) {
        try {
            bookings.cancel(p.getName(), id);
            flash.addFlashAttribute(
                "success",
                "Reserva cancelada. El cupo está disponible otra vez."
            );
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/clases";
    }
}
