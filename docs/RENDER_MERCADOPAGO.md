# Conectar IMPERIO GYM a Mercado Pago en Render

El código está preparado para Checkout Pro con Orders API para Perú (PEN). El flujo es:
seleccionar plan → resumen → **Continuar al pago** → checkout oficial de Mercado Pago →
estado de la orden. En el checkout oficial el comprador elige los medios de pago disponibles
para la cuenta del vendedor. El portal no recibe números de tarjeta ni CVV en este modo.

La activación de la membresía requiere consultar la orden al proveedor y verificar su
acreditación, importe, moneda, vendedor, aplicación y referencia. La URL de retorno no aprueba pagos.
El formulario propio de tarjetas es exclusivamente el simulador local, bloqueado en Render.

## 1. Preparar las cuentas

Necesitas un repositorio GitHub con este proyecto, un servicio de Render, una base PostgreSQL
(por ejemplo Supabase) y una aplicación Checkout Pro en tu cuenta de Mercado Pago Perú.
No hace falta una Public Key para este flujo con redirección: el backend usa el Access Token.

Para las primeras compras utiliza las credenciales de **prueba** de la aplicación y una base de
datos destinada a pruebas. Aunque no muevan dinero real, los pagos aprobados activan membresías
en la base configurada. Las cuentas de socios son las del gimnasio; las credenciales del proveedor
se configuran únicamente en el servidor.

Del panel de Mercado Pago necesitas:

| Dato | Variable del servidor |
| --- | --- |
| Access Token del entorno de prueba | `MERCADOPAGO_ACCESS_TOKEN` |
| ID del vendedor correspondiente a esas credenciales | `MERCADOPAGO_SELLER_ID` |
| ID de la aplicación | `MERCADOPAGO_APPLICATION_ID` |
| Firma secreta de Webhooks del entorno elegido | `MERCADOPAGO_WEBHOOK_SECRET` |

No inventes credenciales ni reutilices las internas del simulador. No las subas a GitHub ni las
incluyas en capturas o conversaciones. En local puedes completar una copia `.env.render`, ignorada por Git.

## 2. Primer despliegue en Render

1. Sube el proyecto a tu repositorio.
2. En Render, crea un **Blueprint** y selecciona el repositorio y su archivo `render.yaml`.
   El Blueprint propone `plan: starter`; revisa el plan y su costo antes de crear el servicio.
3. Completa las variables privadas solicitadas. Usa una conexión JDBC PostgreSQL:
   `jdbc:postgresql://HOST:5432/postgres?sslmode=require`, usuario y contraseña en variables separadas.
   Si usas Supabase, copia los parámetros del **Session pooler**, no del pooler de transacciones.
4. Mantén `MERCADOPAGO_ENABLED=false` durante el primer despliegue. Si aún no obtuviste los datos
   del proveedor, puedes completar las variables de Mercado Pago después en **Environment**.
5. El servicio debe iniciar con `SPRING_PROFILES_ACTIVE=render` y `MERCADOPAGO_SIMULATOR=false`.
   No agregues `local`, `test` ni `payment-test`. El servidor bloquea esas combinaciones en Render.
6. Confirma que `https://TU-SERVICIO.onrender.com/actuator/health` responde con `{"status":"UP"}`.

Render proporciona `PORT` y `RENDER_EXTERNAL_URL`. El proyecto usa esa URL pública automáticamente
para los retornos de Mercado Pago. Si configuras un dominio propio, agrega
`PUBLIC_BASE_URL=https://gym.tudominio.com`, sin ruta, consulta ni fragmento.
Si no necesitas adjuntos de congelamiento, Storage no es necesario para los pagos.

La plantilla [`.env.render.example`](../.env.render.example) contiene las variables para importar
desde **Environment → Add from .env**. Copiarla no configura Render automáticamente.
No importes valores ficticios sobre credenciales que ya estén configuradas.
En un servicio existente, las nuevas variables privadas con `sync: false` se agregan manualmente.

## 3. Configurar Webhooks en Mercado Pago

En la configuración de Webhooks de tu aplicación, selecciona el entorno de pruebas y configura:

```text
https://TU-SERVICIO.onrender.com/webhooks/mercadopago
```

Selecciona el evento **Order (Mercado Pago)** y guarda. Copia la firma secreta al valor privado
`MERCADOPAGO_WEBHOOK_SECRET` en Render. Los IDs de vendedor/aplicación y el Access Token deben
pertenecer al mismo entorno que ese webhook.

El endpoint recibe POST con `data.id`, `x-signature` y `x-request-id`. Un navegador que abra
esa URL por GET no verifica la integración. Un webhook sin firma válida devuelve 401 y no
modifica membresías; uno válido consulta `GET /v1/orders/{id}` antes de procesar el resultado.
La herramienta del proveedor puede usar un ID ficticio: un error al consultar ese ID no prueba
que una compra completa funcione. La comprobación final es una orden de prueba del checkout.

## 4. Validar y habilitar

Opcionalmente valida el formato de tu archivo privado antes de importarlo:

```powershell
Copy-Item .env.render.example .env.render
# Completa .env.render en tu editor, sin publicar su contenido.
python scripts/check-payment-config.py --env-file .env.render --base-url https://TU-SERVICIO.onrender.com
```

La imagen Docker final contiene solo Java y el JAR: el chequeo Python está pensado para tu
equipo o CI, no está instalado en esa imagen.

El chequeo no envía credenciales, no crea órdenes y no valida la autenticidad del token.
Solo indica nombres de variables pendientes, sin imprimir sus valores.
Para activar el checkout, establece `MERCADOPAGO_ENABLED=true` en Render y aplica el reinicio.
El arranque falla con un mensaje de configuración si faltan credenciales, IDs numéricos o URL HTTPS.

## 5. Compra de prueba completa

1. Registra una cuenta de socio en el sitio desplegado y elige un plan.
2. Pulsa **Continuar al pago**. Debe abrir el dominio oficial `www.mercadopago.com.pe`.
3. Usa las tarjetas publicadas en la [documentación de pruebas de Checkout Pro](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/integration-test/test-purchase-with-card).
   Completa los datos de comprador y titular según esa documentación, sin tarjetas reales.
4. Prueba una aprobación y un rechazo. Solo la aprobación acreditada debe activar la membresía.
5. Comprueba la entrega del webhook en el panel del proveedor. En el portal puedes consultar
   el estado desde **Mis pagos** si la notificación tarda.
6. Repite la notificación de la misma orden desde el proveedor: la vigencia no debe extenderse dos veces.
7. Comprueba una operación pendiente: volver al portal no debe convertirla en pagada.

El recibo visual del portal es una representación interna; este proyecto no integra emisión
tributaria con SUNAT. Cobrar mediante Mercado Pago no equivale a emitir una boleta fiscal.
Las pruebas automáticas usan clientes simulados y no sustituyen esta compra en el proveedor.

## 6. Pasar a cobros reales

Tras validar el entorno de pruebas, configura las credenciales y la firma Webhook del entorno
de producción y los IDs correspondientes. Usa una base de producción separada de las pruebas.
Mantén `MERCADOPAGO_SIMULATOR=false`; `MERCADOPAGO_ENABLED=true` significa conectar al proveedor,
no determina por sí solo si el dinero es real: eso depende de las credenciales elegidas.
No cambies de entorno con órdenes inciertas pendientes de conciliación.

El despliegue usa sesiones en memoria: mantén una sola instancia hasta incorporar sesiones
compartidas. Un reinicio cierra sesiones; las cuentas y los pagos en PostgreSQL permanecen.

## Diagnóstico

| Síntoma | Revisar |
| --- | --- |
| El servicio no arranca | Logs de Render, conexión PostgreSQL, perfiles y nombres de variables indicados |
| Botón de pago deshabilitado | `MERCADOPAGO_ENABLED`, credenciales y URL pública |
| Error al crear orden | Entorno del token, cuenta vendedora, país Perú y permisos de Checkout Pro Orders |
| Error de correspondencia del pago | IDs de vendedor/aplicación, moneda e importe; no aprobar manualmente |
| Pago aprobado en Mercado Pago y pendiente en el portal | Entorno, evento y URL del webhook; firma secreta; consulta de estado desde Mis pagos |
| Webhook devuelve 401 | Firma secreta del mismo entorno y cabeceras de firma recibidas |

Fuentes: [órdenes de Checkout Pro](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/create-order),
[Webhooks](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/notifications),
[URLs de retorno](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/web-integration/configure-back-urls),
[Blueprints de Render](https://render.com/docs/blueprint-spec).
