# IMPERIO GYM

Portal funcional en español (`es-PE`) basado en el ZIP de Figma Make. Java 25, Spring Boot 3.5.7, Maven, Spring MVC, Thymeleaf, Spring Security, JPA, Bean Validation y Flyway. Producción usa PostgreSQL de Supabase; el despliegue está preparado para Render. El producto no necesita Node, React ni Vite.

La estructura MVC por capas se describe en [docs/ARQUITECTURA.md](docs/ARQUITECTURA.md).

## Ejecutar localmente

Requisitos: JDK 25 y acceso a Maven Central la primera vez. El Wrapper descarga Maven 3.9.11.

```powershell
.\mvnw.cmd verify
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

En Linux/macOS: `./mvnw verify` y `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`. Alternativa con Maven instalado: sustituir el Wrapper por `mvn`.

Abrir http://localhost:8080. El perfil `local` utiliza H2 en memoria (`imperio_local`); los datos se eliminan al detener la aplicación. Se inicializa con las mismas migraciones de tablas y planes. Es una alternativa de desarrollo, no reemplaza la verificación contra Supabase. No hay usuarios ni membresías ficticias precargadas. Crea una cuenta desde el portal. El registro conserva el plan seleccionado y pide iniciar sesión para continuar.

```powershell
java -jar target/imperio-gym-1.0.0.jar --spring.profiles.active=local
```

El perfil `local` no necesita variables `DATABASE_*` ni credenciales de Supabase para arrancar. Los adjuntos requieren configurar Storage. Para inspeccionar H2, abrir http://localhost:8080/h2-console y usar la URL JDBC de `application-local.properties`, usuario `sa` y contraseña vacía.

En este equipo también se descargaron JDK 25 y Maven en `.tools/` (ignorados por Git). `scripts/setup-tools.ps1` permite repetir esa instalación local. Para usarla:

```powershell
$env:JAVA_HOME = Join-Path $PWD '.tools/jdk-25'
& '.tools/apache-maven-3.9.11/bin/mvn.cmd' '-Dmaven.repo.local=.tools/m2' verify
```

## Pasarela de pago simulada

Consulta las tablas y los pasos de prueba en [README_CREDENCIALES_PAGO.md](README_CREDENCIALES_PAGO.md).

Para probar la compra completa sin credenciales ni cobros reales:

```powershell
.\scripts\start-payment-demo.ps1
```

También puedes ejecutar `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,payment-test"` con JDK 25. Detén cualquier instancia previa en el puerto 8080 antes de iniciar.

Abre http://localhost:8080, crea una cuenta o inicia sesión, selecciona un plan y pulsa **Continuar al pago**. Elige **Yape**, **tarjeta de crédito o débito**, o **Plin**. Los botones **Cargar pago aprobado** y **Cargar pago rechazado** completan las credenciales ficticias consultadas en la base de datos; después pulsa **Confirmar y pagar**. También puedes ingresarlas manualmente.

- Aprobado: activa la membresía de demostración y muestra una boleta imprimible sin validez tributaria.
- Rechazado o cancelado: no activa una membresía y permite volver a intentar con una nueva orden.
- Datos manuales: tarjeta `5031 7557 3453 0604`, titular `APRO` (aprobado) o `FUND` (rechazado), vencimiento `12/99`, CVV `123`. No uses tarjetas reales.

| Método | Resultado | Celular ficticio | Código de prueba |
| --- | --- | --- | --- |
| Yape | Aprobado | `900000001` | `111111` |
| Yape | Rechazado | `900000002` | `222222` |
| Plin | Aprobado | `900000003` | `333333` |
| Plin | Rechazado | `900000004` | `444444` |

La tabla `gym.demo_payment_credentials` contiene solo credenciales ficticias públicas. Se inicializa al arrancar con el simulador habilitado, sin sobrescribir registros existentes. El servidor verifica el método y todos los datos contra esta tabla; un código incorrecto conserva la orden pendiente. Los códigos fijos no proceden de las aplicaciones reales de Yape o Plin. No abras esas aplicaciones ni realices transferencias para probar el portal. El historial y la boleta muestran el método utilizado.

El perfil `payment-test`, combinado con `local`, conserva cuentas, credenciales ficticias, membresías y pagos en `data/payment-demo.mv.db`. El perfil `local` solo sigue usando su base en memoria independiente. Los datos enviados por el formulario no se almacenan: se comparan con las credenciales ficticias ya registradas. La simulación queda bloqueada en Render y no puede combinarse con Mercado Pago habilitado.

## Funciones y reglas

- Inicio con imagen, tipografía, paleta, secciones y tres planes de la referencia: S/ 89.99, S/ 114.99 y S/ 179.99. Los precios y descuentos vienen de PostgreSQL.
- Registro y acceso con BCrypt (coste 12), sesión de servidor, logout POST, CSRF, validación del servidor, cabeceras de seguridad y selección de plan conservada en sesión.
- Cuenta con membresía, inicio, vencimiento, estado e intenciones propias. Las consultas nunca aceptan un socio elegido por el navegador.
- Compra/renovación pendiente con importe y duración capturados desde la base de datos. El bloqueo transaccional del socio y una restricción única impiden duplicar el mismo plan/operación pendiente, incluso con envíos simultáneos.
- Congelamiento por salud/viaje: requiere membresía activa, motivo de 10–1000 caracteres, fechas desde hoy hasta el vencimiento y ausencia de periodos solapados. Persiste como `ENVIADA`. Su envío no altera la membresía.
- Documento opcional privado: hasta 5 MB, PDF/JPG/PNG, validación de extensión, MIME y firma binaria. La descarga pasa por una consulta del propietario y fuerza descarga, sin URL pública. No se registra la solicitud si falla la carga. Si falla la transacción se intenta eliminar el objeto; si la compensación falla, se registra su ruta para conciliación. No incluye un antivirus.
- Preferencias persistentes de WhatsApp (número, 7 días/1 día). **WhatsApp está pendiente de integración: no envía ni programa mensajes.**
- Accesibilidad local: escala, contraste, paletas, foco, lectura fácil, guía de lectura, controles grandes y avisos visuales. Subtítulos y señas se guardan como preferencias para contenido futuro; no hay contenido audiovisual actual. Diálogo nativo con Escape, confinamiento de foco y retorno al botón. Sin JavaScript, los formularios y la navegación principal siguen funcionando.

Las reglas de negocio usan `Clock` con `America/Lima`. No se usan las fechas fijas ni los usuarios de la demo. Las sesiones se almacenan en memoria y se invalidan al reiniciar el servicio; usar una instancia mientras no se incorpore Spring Session o afinidad de sesiones.

## Supabase PostgreSQL

1. Crear un proyecto y guardar la contraseña de la base de datos.
2. En **Connect**, obtener host, puerto, usuario y base de datos. Usar JDBC, no la API REST de Supabase ni Supabase Auth.
3. Configurar `DATABASE_URL`, `DATABASE_USERNAME` y `DATABASE_PASSWORD` como variables del proceso. `.env.example` tiene nombres y valores ficticios; Spring Boot no lee `.env` por sí solo.
4. Arrancar sin el perfil `local`. Flyway crea el esquema privado `gym`, tablas, restricciones e índices, y carga los tres planes. Hibernate solo valida el esquema (`ddl-auto=validate`).

Conexión directa con TLS:

```text
jdbc:postgresql://db.PROJECT_REF.supabase.co:5432/postgres?sslmode=require
usuario: postgres
```

La conexión directa puede requerir IPv6. Cuando Render no tenga esa conectividad, usar **Session pooler** (Supavisor, modo sesión, puerto 5432), copiando los parámetros de Connect:

```text
jdbc:postgresql://aws-0-REGION.pooler.supabase.com:5432/postgres?sslmode=require
usuario: postgres.PROJECT_REF
```

No usar el pooler en modo transacción para esta configuración. Hikari mantiene como máximo 5 conexiones. La contraseña va en su variable separada y no se concatena a la URL. `sslmode=require` cifra el transporte; para verificar además certificado y hostname, descargar el certificado indicado por Supabase y usar `sslmode=verify-full&sslrootcert=/ruta/certificado.crt` con un archivo legible por el contenedor.

El esquema `gym` no debe añadirse a los esquemas expuestos de la Data API. La migración PostgreSQL revoca acceso a `anon`, `authenticated` y `PUBLIC` y habilita RLS en tablas personales. JDBC utiliza el propietario del esquema para las migraciones y operaciones del portal; Spring Security y las consultas por propietario controlan el acceso. Si se separan usuarios de migración y ejecución, definir explícitamente sus permisos/políticas antes de cambiar la conexión.

Fuente: [conexiones y pooler de Supabase](https://supabase.com/docs/guides/database/connecting-to-postgres).

## Documentos privados en Storage

Ejecutar [docs/supabase-storage.sql](docs/supabase-storage.sql) en el SQL Editor, o crear un bucket **privado** `freeze-documents` con límite de 5 MB y los tipos indicados. Configurar `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY` y `SUPABASE_STORAGE_BUCKET` solo en el backend. La clave service_role no se incluye en plantillas, JavaScript ni Git.

La autenticación del socio pertenece a Spring Security; el navegador no usa la clave de Storage. El backend organiza objetos por UUID de socio/solicitud y registra ruta, nombre seguro, tipo y tamaño en PostgreSQL. Si falta la configuración, el formulario funciona sin adjunto y devuelve un error explícito si se intenta adjuntar uno. No crear políticas de lectura pública.

Referencia: [cargas estándar de Supabase Storage](https://supabase.com/docs/guides/storage/uploads/standard-uploads).

## Render

Para conectar pagos, sigue la [guía de Render y Mercado Pago](docs/RENDER_MERCADOPAGO.md).
Incluye la plantilla `.env.render.example`, validación de configuración, Webhooks y la compra de prueba.
El perfil `render` usa `RENDER_EXTERNAL_URL` automáticamente; los pagos quedan deshabilitados hasta configurar credenciales.

1. Subir este repositorio a tu proveedor Git.
2. Crear un Blueprint desde `render.yaml` o un Web Service con runtime Docker y el `Dockerfile` incluido.
3. Completar las variables del ejemplo en Render. No establecer `SPRING_PROFILES_ACTIVE=local` en producción. El Blueprint propone el plan Starter; elegir el plan apropiado en Render antes de desplegar.
4. Render proporciona `PORT`; Spring escucha en `${PORT:8080}`. Mantener `COOKIE_SECURE=true` y acceder por HTTPS.
5. Health check: `/actuator/health` (sin autenticación, sin detalles internos). Devuelve 200 cuando la aplicación y su base de datos están disponibles.
6. Comprobar las migraciones en los logs, registrar dos socios, verificar aislamiento y probar un adjunto de cada formato con el bucket privado.

El Dockerfile compila y prueba con Java 25; el contenedor final usa JRE 25 y un usuario sin privilegios. Solo copia el JAR; no incluye la referencia, documentos originales, herramientas de QA ni credenciales. Para comprobar Docker localmente: `docker build -t imperio-gym .` y `docker run --env-file .env -p 8080:8080 imperio-gym` (con variables reales de Supabase).

Fuentes: [Blueprint de Render](https://render.com/docs/blueprint-spec), [health checks](https://render.com/docs/health-checks).

## Administración, clases y Mercado Pago

El portal incluye gestión de coaches, clientes, disponibilidad, horarios y reservas con membresía activa. La integración de Mercado Pago usa Checkout Pro (Orders API), firma de Webhooks y consulta de la orden desde el servidor antes de acreditar una membresía. Se configura exclusivamente con variables de entorno y una URL pública HTTPS; sin credenciales los pagos permanecen deshabilitados.

Las reglas, las variables y los pasos de prueba están en [docs/ADMINISTRACION_Y_PAGOS.md](docs/ADMINISTRACION_Y_PAGOS.md). Las compras pendientes no se activan por la redirección del navegador y los eventos repetidos no duplican la vigencia.

## Pruebas y referencia visual

`mvn verify` ejecuta pruebas de integración de MVC, autenticación, CSRF, registro/BCrypt, recuperación de plan, aislamiento entre socios, precios del servidor, concurrencia/idempotencia, compras y renovaciones sin activación, congelamientos, adjuntos inválidos/fallo de Storage y preferencias. `src/test/resources` usa H2 aislada; no necesita ni modifica cuentas de Supabase.

La revisión visual y sus límites se documentan en [docs/VERIFICACION.md](docs/VERIFICACION.md). Los originales del ZIP se extrajeron en `reference/`, ignorado por Git y Docker. La aplicación conserva el CSS adaptado, el favicon y la imagen de Unsplash referenciada por el exportado. Las fuentes Inter y Barlow Condensed se sirven localmente; no necesita Google Fonts en tiempo de ejecución.

Cambios deliberados frente al prototipo: acceso y registro son páginas accesibles en lugar de modales; la pasarela Culqi, sus métodos, procesamiento y resultados simulados se sustituyen por resumen e intención pendiente; el historial muestra operaciones persistentes reales; las preferencias no anuncian envíos. La recuperación de contraseña simulada y la guía de demo no se presentan como funciones reales.
