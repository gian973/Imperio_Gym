package pe.imperiogym.service;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Published fictitious credentials, seeded exclusively when simulation is enabled. */
@Service
public class DemoPaymentCredentials implements ApplicationRunner {

    public record Credential(
        String id,
        String method,
        String identifier,
        String holder,
        String expiry,
        String secret,
        String outcome
    ) {
        public boolean approved() {
            return "approved".equals(outcome);
        }

        public String displayIdentifier() {
            return "card".equals(method) ? identifier.replaceAll("(.{4})(?!$)", "$1 ") : identifier;
        }
    }

    private final JdbcTemplate jdbc;
    private final MercadoPagoGateway gateway;
    private final Clock clock;

    public DemoPaymentCredentials(JdbcTemplate jdbc, MercadoPagoGateway gateway, Clock clock) {
        this.jdbc = jdbc;
        this.gateway = gateway;
        this.clock = clock;
    }

    public static boolean supports(String method) {
        return method != null && Set.of("credit", "debit", "yape", "plin").contains(method);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!gateway.simulatorMode()) return;
        seed("card-approved", "card", "5031755734530604", "APRO", "12/99", "123", "approved");
        seed("card-failed", "card", "5031755734530604", "FUND", "12/99", "123", "failed");
        seed("yape-approved", "yape", "900000001", "", "", "111111", "approved");
        seed("yape-failed", "yape", "900000002", "", "", "222222", "failed");
        seed("plin-approved", "plin", "900000003", "", "", "333333", "approved");
        seed("plin-failed", "plin", "900000004", "", "", "444444", "failed");
    }

    private void seed(
        String id,
        String method,
        String identifier,
        String holder,
        String expiry,
        String secret,
        String outcome
    ) {
        jdbc.update(
            """
            INSERT INTO gym.demo_payment_credentials (id,method,identifier,holder,expiry,secret,outcome)
            SELECT ?,?,?,?,?,?,? WHERE NOT EXISTS (SELECT 1 FROM gym.demo_payment_credentials WHERE id=?)
            """,
            id,
            method,
            identifier,
            holder,
            expiry,
            secret,
            outcome,
            id
        );
    }

    public List<Credential> forMethod(String method) {
        if (!gateway.simulatorMode()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!supports(method)) throw new IllegalArgumentException("Selecciona un método de pago.");
        String type = Set.of("credit", "debit").contains(method) ? "card" : method;
        return jdbc.query(
            """
            SELECT id,method,identifier,holder,expiry,secret,outcome
            FROM gym.demo_payment_credentials WHERE method=? ORDER BY outcome,id
            """,
            (rs, row) ->
                new Credential(
                    rs.getString("id"),
                    rs.getString("method"),
                    rs.getString("identifier"),
                    rs.getString("holder"),
                    rs.getString("expiry"),
                    rs.getString("secret"),
                    rs.getString("outcome")
                ),
            type
        );
    }

    public String resolve(
        String method,
        String number,
        String holder,
        String expiry,
        String cvv,
        String phone,
        String code
    ) {
        List<Credential> credentials = forMethod(method);
        boolean card = Set.of("credit", "debit").contains(method);
        String identifier = card ? value(number).replace(" ", "") : value(phone);
        String normalizedHolder = card ? value(holder).toUpperCase(Locale.ROOT) : "";
        String secret = value(card ? cvv : code);
        if (card) {
            String expiration = value(expiry);
            if (!expiration.matches("(0[1-9]|1[0-2])/[0-9]{2}")) {
                throw new IllegalArgumentException("Escribe el vencimiento con formato MM/AA.");
            }
            YearMonth date = YearMonth.of(
                2000 + Integer.parseInt(expiration.substring(3)),
                Integer.parseInt(expiration.substring(0, 2))
            );
            if (date.isBefore(YearMonth.now(clock))) {
                throw new IllegalArgumentException("La tarjeta de prueba está vencida.");
            }
        } else if (!identifier.matches("9[0-9]{8}") || !secret.matches("[0-9]{6}")) {
            throw new IllegalArgumentException(
                "Ingresa el celular ficticio de 9 dígitos y el código de prueba de 6 dígitos."
            );
        }
        return credentials
            .stream()
            .filter(
                c ->
                    c.identifier().equals(identifier) &&
                    c.holder().equals(normalizedHolder) &&
                    c.secret().equals(secret) &&
                    (!card || c.expiry().equals(value(expiry)))
            )
            .findFirst()
            .map(Credential::outcome)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Los datos no coinciden con una credencial de prueba. Usa los datos ficticios mostrados para este método."
                )
            );
    }

    private static String value(String input) {
        return input == null ? "" : input.strip();
    }
}
