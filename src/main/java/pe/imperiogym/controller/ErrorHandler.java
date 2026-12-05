package pe.imperiogym.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import pe.imperiogym.service.PaymentService;
import pe.imperiogym.service.PortalService;

@ControllerAdvice
public class ErrorHandler {

    private final PortalService service;
    private final PaymentService payments;

    public ErrorHandler(PortalService service, PaymentService payments) {
        this.service = service;
        this.payments = payments;
    }

    @ModelAttribute
    void common(Model model, java.security.Principal principal, HttpServletRequest request) {
        model.addAttribute("signedIn", principal != null);
        model.addAttribute("today", service.today());
        model.addAttribute("nowTime", java.time.LocalTime.now(service.clock()));
        model.addAttribute("paymentReady", payments.ready());
        model.addAttribute("paymentSimulator", payments.simulatorMode());
        model.addAttribute("currentPath", request == null ? "/" : request.getRequestURI());
        if (principal != null) model.addAttribute("member", service.member(principal.getName()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
    String largeFile(Model model, java.security.Principal principal, HttpServletRequest request) {
        common(model, principal, request);
        model.addAttribute(
            "error",
            "El documento supera 5 MB. La solicitud no se envió. Vuelve a intentarlo con un archivo más pequeño."
        );
        return "error";
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    String invalid(Model model, java.security.Principal principal, HttpServletRequest request) {
        common(model, principal, request);
        model.addAttribute(
            "error",
            "No se pudo completar la operación. Revisa los datos o inténtalo nuevamente."
        );
        return "error";
    }
}
