package pe.imperiogym.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.Objects;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.imperiogym.dto.Forms;
import pe.imperiogym.service.PortalService;

@Controller
public class AccountSettingsController {

    private final PortalService service;

    public AccountSettingsController(PortalService service) {
        this.service = service;
    }

    @GetMapping("/seguridad")
    String security(Model model) {
        model.addAttribute("passwordChange", new Forms.PasswordChange("", "", ""));
        return "security";
    }

    @PostMapping("/seguridad")
    String changePassword(
        @Valid @ModelAttribute("passwordChange") Forms.PasswordChange form,
        BindingResult errors,
        Principal principal,
        HttpServletRequest request
    ) throws Exception {
        if (
            errors.getTarget() != null && !Objects.equals(form.password(), form.confirmPassword())
        ) {
            errors.rejectValue("confirmPassword", "mismatch", "Las contraseñas no coinciden.");
        }
        if (!errors.hasErrors()) {
            if (service.changePassword(principal.getName(), form)) {
                request.logout();
                request.getSession().invalidate();
                return "redirect:/login?passwordChanged";
            }
            errors.rejectValue(
                "currentPassword",
                "incorrect",
                "La contraseña actual es incorrecta."
            );
        }
        return "security";
    }
}
