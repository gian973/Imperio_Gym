import importlib.util
import tempfile
import unittest
from pathlib import Path

spec = importlib.util.spec_from_file_location("payment_config", Path(__file__).with_name("check-payment-config.py"))
config = importlib.util.module_from_spec(spec)
spec.loader.exec_module(config)


class PaymentConfigTest(unittest.TestCase):
    def valid(self):
        return dict(
            DATABASE_URL="jdbc:postgresql://db.example.test:5432/postgres?sslmode=require",
            DATABASE_USERNAME="postgres", DATABASE_PASSWORD="private-password",
            MERCADOPAGO_ACCESS_TOKEN="private-token", MERCADOPAGO_WEBHOOK_SECRET="private-secret",
            MERCADOPAGO_SELLER_ID="123", MERCADOPAGO_APPLICATION_ID="456",
            SPRING_PROFILES_ACTIVE="render", RENDER_EXTERNAL_URL="https://gym.onrender.com",
        )

    def test_render_url_and_disabled_payments_can_be_prepared(self):
        self.assertEqual(config.validate(self.valid()), [])

    def test_no_secret_values_in_validation_errors(self):
        values = self.valid()
        values.update(MERCADOPAGO_SELLER_ID="private-secret", MERCADOPAGO_SIMULATOR="true")
        errors = str(config.validate(values))
        self.assertIn("MERCADOPAGO_SELLER_ID", errors)
        self.assertIn("SIMULATOR", errors)
        self.assertNotIn("private-secret", errors)
        self.assertNotIn("private-token", errors)

    def test_example_file_is_not_ready_for_payments(self):
        values = config.read_env(Path(__file__).resolve().parents[1] / ".env.render.example")
        self.assertTrue(config.validate(values))

    def test_url_rejects_http_path_and_fragment(self):
        for url in ("http://gym.test", "https://gym.test/path", "https://gym.test#fragment"):
            values = self.valid()
            values["PUBLIC_BASE_URL"] = url
            self.assertTrue(config.validate(values))

    def test_env_file_is_read_as_data(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / ".env.render"
            path.write_text('# comment\nTOKEN="$(arbitrary-command)"\n', encoding="utf-8")
            self.assertEqual(config.read_env(path)["TOKEN"], "$(arbitrary-command)")


if __name__ == "__main__":
    unittest.main()
