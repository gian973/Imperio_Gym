# Verificación de IMPERIO GYM

Realizada el 25 de noviembre de 2026, zona America/Lima. Herramientas: Temurin JDK 21.0.13.1, Maven 3.9.11, Chromium/Playwright 1.61.1 y PostgreSQL 17.6 aislado en el workspace.

## Compilación y pruebas

Se ejecutó `mvn -B verify` con Java 21. Resultado: **BUILD SUCCESS**, JAR ejecutable `target/imperio-gym-1.0.0.jar`. La suite comprende 18 pruebas, sin errores ni fallos.

La misma suite se ejecutó contra PostgreSQL 17.6 con:

```powershell
mvn -B test `
  "-Dspring.datasource.url=jdbc:postgresql://127.0.0.1:54329/postgres" `
  "-Dspring.datasource.username=postgres" `
  "-Dspring.datasource.password=" `
  "-Dspring.flyway.locations=classpath:db/migration,classpath:db/postgresql"
```

Resultado: **18 pruebas aprobadas**, migraciones V1, V2 y V3 aplicadas. Usar exclusivamente una base de pruebas: la suite limpia sus tablas entre casos. Los comandos de este equipo también incluyeron `-Dmaven.repo.local=.tools/m2` y `-Ddebug=false`; se utilizó el Maven local instalado por `scripts/setup-tools.ps1`.

Cobertura:

- Registro con validación y BCrypt; selección conservada al crear cuenta y acceder.
- Login válido e inválido; rutas protegidas; CSRF y cierre de sesión POST.
- Aislamiento entre socios para operaciones, solicitudes y archivos.
- Precio del servidor pese a manipulación del formulario.
- Compra pendiente sin crear membresía; renovación pendiente sin modificar plan, estado ni vencimiento.
- Reenvíos y ocho llamadas concurrentes producen una sola intención para socio/plan/operación.
- Congelamiento válido persistido; membresía inexistente, fechas fuera de vigencia y solapamientos rechazados.
- Tipos y tamaños de archivo inválidos; almacenamiento no configurado; carga fallida sin registrar la solicitud.
- Metadatos y descarga privada del propietario; compensación del objeto cuando falla PostgreSQL. Los casos de carga exitosa usan un doble de Storage, no se presentan como una conexión real con Supabase.
- Preferencias de WhatsApp persistidas y validadas; reloj de negocio en America/Lima.

## Navegador y comparación visual

Se ejecutó la exportación original con `npm install` y `npm run dev -- --host 127.0.0.1`, exclusivamente dentro de `reference/`. Se capturó el inicio original en escritorio y móvil y se comparó visualmente con Thymeleaf. El producto conserva fotografía, paleta, tipografía, disposición de bloques y tarjetas de planes.

Se ejecutaron:

```text
node scripts/visual-qa.cjs
node scripts/active-member-qa.cjs
node scripts/responsive-review.cjs
```

Los scripts usan la aplicación en el puerto 8080 y la referencia en 8443. Playwright se instaló solo en `.tools/qa`, fuera del producto. La segunda revisión utiliza una membresía de prueba creada por `seed-visual-fixture.py` exclusivamente para la cuenta desechable `visual.*@example.test`. Los datos de QA se guardaron en `.tools/visual-db`, separados del perfil local normal. No se añadió un activador de membresías a la aplicación.

Para instalar la herramienta de navegador: `npm install --prefix .tools/qa playwright@1.61.1`. Debe existir el navegador compatible; si falta, instalarlo con `node .tools/qa/node_modules/playwright/cli.js install chromium`. Los scripts de QA son auxiliares y no intervienen en el arranque ni en el Dockerfile.

Resultados:

- 16 capturas del recorrido inicial y 7 de membresía activa, renovación, congelamiento enviado y error de solapamiento.
- 34 comprobaciones finales de ancho/visualización a **320, 390, 768 y 1440 px**, sin desbordamiento horizontal de la página.
- Registro, login, resumen de plan, compra pendiente, reenvío sin duplicado, guardado de preferencias y logout verificados en navegador.
- Membresía activa, renovación sin prórroga, solicitud enviada y solapamiento rechazado verificados con datos de prueba persistentes.
- Diálogo: recorrido con Tab, Escape, retorno al botón y escala persistida tras recargar. Alto contraste claro/oscuro revisado. Formularios con etiquetas, autocompletado, resumen de errores y navegación real.
- Sin errores JavaScript en los recorridos; la revisión final tampoco encontró errores de consola.

Evidencias: `docs/screenshots/`, `visual-results.json`, `active-visual-results.json` y `responsive-results.json`. Las capturas con `final` muestran la revisión más reciente. No se afirma una certificación WCAG ni una prueba con lector de pantalla real.

## Límites y pasos pendientes

- **Supabase real:** no se recibieron credenciales. PostgreSQL y las migraciones se probaron localmente; conexión TLS/pooler del proyecto real, bucket privado, clave de servicio, carga y descarga remotas siguen pendientes.
- **Render/Docker:** se entregan Dockerfile, Blueprint y health check; este equipo no dispone de Docker y no se ejecutó la imagen ni se publicó en Render. Verificar ambos al configurar el servicio.
- **Pagos y WhatsApp:** pendientes por requisito, sin proveedores ficticios ni mensajes enviados.
- **Pantallas deliberadamente sustituidas:** Culqi/métodos de pago, procesamiento y éxito/rechazo simulados; el producto muestra resumen e intención pendiente. Acceso y registro conservan el estilo en páginas separadas. Se omiten recuperación de contraseña simulada y guía de demo.
- **Estados de revisión administrativa:** la interfaz admite `ENVIADA`, `EN_REVISION`, `APROBADA` y `RECHAZADA` persistidos; el recorrido visual cubrió envío y errores. No se incluyó un panel administrativo ni se verificaron visualmente aprobaciones/rechazos reales.
- No se comprobaron NVDA/VoiceOver/TalkBack, Safari en un dispositivo real ni zoom nativo del navegador al 200 %. Se revisó la escala propia del portal al 150 % y el ancho de 320 px.
