"""Validate Render/Mercado Pago settings without printing secret values or creating payments."""

import argparse
import os
import sys
from pathlib import Path
from urllib.parse import urlsplit


def read_env(path):
    values = {}
    for line in Path(path).read_text(encoding="utf-8-sig").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if "=" not in line:
            raise ValueError("El archivo debe contener líneas NOMBRE=VALOR.")
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip().strip('"\'')
    return values


def validate(values):
    errors = []
    required = [
        "DATABASE_URL", "DATABASE_USERNAME", "DATABASE_PASSWORD",
        "MERCADOPAGO_ACCESS_TOKEN", "MERCADOPAGO_WEBHOOK_SECRET",
        "MERCADOPAGO_SELLER_ID", "MERCADOPAGO_APPLICATION_ID",
    ]
    for key in required:
        value = values.get(key, "").strip()
        if not value or any(marker in value.upper() for marker in (
            "REEMPLAZAR", "CAMBIAR", "PROJECT_REF", "REGION", "TOKEN_DE_PRUEBA"
        )):
            errors.append(f"{key}: falta completar un valor válido.")
    for key in ("MERCADOPAGO_SELLER_ID", "MERCADOPAGO_APPLICATION_ID"):
        if not values.get(key, "").isascii() or not values.get(key, "").isdigit():
            errors.append(f"{key}: debe contener únicamente dígitos.")
    if values.get("MERCADOPAGO_SIMULATOR", "false").lower() != "false":
        errors.append("MERCADOPAGO_SIMULATOR debe ser false en Render.")
    if values.get("MERCADOPAGO_ENABLED", "false").lower() not in ("true", "false"):
        errors.append("MERCADOPAGO_ENABLED debe ser true o false.")
    profiles = {p.strip() for p in values.get("SPRING_PROFILES_ACTIVE", "").split(",")}
    if "render" not in profiles or profiles.intersection({"local", "test", "payment-test"}):
        errors.append("SPRING_PROFILES_ACTIVE debe incluir render y excluir local/test/payment-test.")
    if values.get("COOKIE_SECURE", "true").lower() != "true":
        errors.append("COOKIE_SECURE debe ser true.")
    if not values.get("DATABASE_URL", "").startswith("jdbc:postgresql://"):
        errors.append("DATABASE_URL debe ser una conexión JDBC PostgreSQL.")
    base = values.get("PUBLIC_BASE_URL") or values.get("RENDER_EXTERNAL_URL", "")
    try:
        uri = urlsplit(base)
        if (uri.scheme != "https" or not uri.hostname or uri.username or uri.password
                or uri.path.strip("/") or uri.query or uri.fragment):
            raise ValueError()
        uri.port  # Reject malformed ports without echoing the supplied URL.
    except ValueError:
        errors.append("PUBLIC_BASE_URL o RENDER_EXTERNAL_URL: usa una URL base HTTPS sin ruta.")
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--env-file", help="Archivo privado .env.render; no se ejecuta su contenido.")
    parser.add_argument("--base-url", help="URL HTTPS del servicio para validar antes de importar a Render.")
    args = parser.parse_args()
    values = dict(os.environ)
    if args.env_file:
        try:
            values.update(read_env(args.env_file))
        except (OSError, ValueError):
            print("No se pudo leer el archivo de configuración. Revisa su ruta y formato.", file=sys.stderr)
            return 1
    if args.base_url:
        values["PUBLIC_BASE_URL"] = args.base_url
    errors = validate(values)
    if errors:
        print("Configuración pendiente:")
        for error in errors:
            print(f"- {error}")
        return 1
    print("Configuración válida en formato. No se consultó Mercado Pago ni se creó un cobro.")
    print("Confirma que token, vendedor, aplicación y firma pertenecen al mismo entorno en el panel.")
    if values.get("MERCADOPAGO_ENABLED", "false").lower() != "true":
        print("Los pagos siguen deshabilitados. Habilítalos después de configurar el webhook.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
