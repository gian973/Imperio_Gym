package pe.imperiogym.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.*;
import java.nio.charset.StandardCharsets;

@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StrongPassword.Validator.class)
public @interface StrongPassword {
    String message() default "Usa entre 8 y 64 caracteres, una mayúscula, una minúscula y un número o símbolo, sin superar 72 bytes.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<StrongPassword, String> {

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            return (
                value != null &&
                value.length() >= 8 &&
                value.length() <= 64 &&
                value.getBytes(StandardCharsets.UTF_8).length <= 72 &&
                value.matches("(?s).*[A-Z].*") &&
                value.matches("(?s).*[a-z].*") &&
                value.matches("(?s).*(?:[0-9]|[^A-Za-z0-9\\s]).*")
            );
        }
    }
}
