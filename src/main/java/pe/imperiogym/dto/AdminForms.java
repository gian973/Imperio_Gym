package pe.imperiogym.dto;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import pe.imperiogym.validation.StrongPassword;

public class AdminForms {

    public record CoachCreate(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(max = 20) String phone,
        @NotBlank @Size(max = 120) String specialty,
        @StrongPassword String password,
        @NotBlank String confirmPassword
    ) {}

    public record CoachEdit(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull @Size(max = 20) String phone,
        @NotBlank @Size(max = 120) String specialty,
        @NotNull Boolean enabled
    ) {}

    public record Availability(
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaInicio,
        @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaFin
    ) {}
}
