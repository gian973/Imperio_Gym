package pe.imperiogym.service;

import java.time.YearMonth;
import java.util.Locale;

/** Only accepts the published fictitious card; never sends or stores card data. */
public final class TestCardPayment {

    private TestCardPayment() {}

    public static String outcome(String number, String holder, String expiry, String cvv) {
        if (number == null || !java.util.Set.of("5031755734530604", "4009175332806176")
            .contains(number.replace(" ", ""))) {
            throw new IllegalArgumentException("Usa exclusivamente la tarjeta de prueba indicada.");
        }
        if (!"123".equals(cvv)) {
            throw new IllegalArgumentException("El código de seguridad de prueba es 123.");
        }
        if (expiry == null || !expiry.matches("(0[1-9]|1[0-2])/[0-9]{2}")) {
            throw new IllegalArgumentException("Escribe el vencimiento con formato MM/AA.");
        }
        YearMonth expiration = YearMonth.of(
            2000 + Integer.parseInt(expiry.substring(3)),
            Integer.parseInt(expiry.substring(0, 2))
        );
        if (expiration.isBefore(YearMonth.now(java.time.ZoneId.of("America/Lima")))) {
            throw new IllegalArgumentException("La tarjeta de prueba está vencida.");
        }
        return switch (holder == null ? "" : holder.strip().toUpperCase(Locale.ROOT)) {
            case "APRO" -> "approved";
            case "OTHE", "FUND" -> "failed";
            default -> throw new IllegalArgumentException(
                "Usa APRO para aprobar u OTHE/FUND para rechazar el pago de prueba."
            );
        };
    }
}
