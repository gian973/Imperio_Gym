package pe.imperiogym.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import pe.imperiogym.validation.StrongPassword;

public class Forms {

    public record Registration(
        @NotBlank(message = "Escribe tu nombre.") @Size(
            max = 100,
            message = "Usa hasta 100 caracteres."
        ) String name,
        @NotBlank(message = "Escribe tu correo.") @Email(
            message = "Escribe un correo válido."
        ) @Pattern(
            regexp = "[^\\s@]+@[^\\s@]+\\.[^\\s@]+",
            message = "Escribe un correo válido."
        ) @Size(max = 254) String email,
        @StrongPassword String password,
        @NotBlank(message = "Confirma tu contraseña.") String confirmPassword,
        @NotNull(message = "Debes aceptar las condiciones del portal.") @AssertTrue(
            message = "Debes aceptar las condiciones del portal."
        ) Boolean terms
    ) {}

    public record PasswordChange(
        @NotBlank(message = "Escribe tu contraseña actual.") String currentPassword,
        @StrongPassword String password,
        @NotBlank(message = "Confirma tu contraseña.") String confirmPassword
    ) {}

    public record Schedule(
        @NotBlank(message = "Escribe el nombre de la clase.") @Size(
            max = 100,
            message = "Usa hasta 100 caracteres."
        ) String name,
        @NotNull(message = "Selecciona la fecha.") @DateTimeFormat(
            iso = DateTimeFormat.ISO.DATE
        ) LocalDate date,
        @NotNull(message = "Escribe la hora de inicio.") @DateTimeFormat(
            iso = DateTimeFormat.ISO.TIME
        ) java.time.LocalTime horaInicio,
        @NotNull(message = "Escribe la hora de fin.") @DateTimeFormat(
            iso = DateTimeFormat.ISO.TIME
        ) java.time.LocalTime horaFin,
        @NotNull(message = "Escribe el cupo máximo.") @Min(
            value = 1,
            message = "El cupo debe ser un número entero mayor que 0."
        ) Integer cupoMaximo,
        @NotNull(message = "Selecciona un coach.") java.util.UUID coachId,
        @NotBlank(message = "Escribe la sala.") @Size(max = 80) String room
    ) {}

    public record Freeze(
        @Pattern(
            regexp = "Salud|Viaje",
            message = "Selecciona salud o viaje."
        ) @NotNull String kind,
        @NotNull(message = "Selecciona la fecha de inicio.") @DateTimeFormat(
            iso = DateTimeFormat.ISO.DATE
        ) LocalDate start,
        @NotNull(message = "Selecciona la fecha final.") @DateTimeFormat(
            iso = DateTimeFormat.ISO.DATE
        ) LocalDate end,
        @NotBlank(message = "Escribe el motivo.") @Size(
            min = 10,
            max = 1000,
            message = "Escribe entre 10 y 1000 caracteres."
        ) String reason
    ) {}

    public record Preferences(
        Boolean whatsapp,
        @Size(max = 20) String phone,
        Boolean notice7,
        Boolean notice1
    ) {
        public Preferences {
            whatsapp = Boolean.TRUE.equals(whatsapp);
            notice7 = Boolean.TRUE.equals(notice7);
            notice1 = Boolean.TRUE.equals(notice1);
        }
    }
}
