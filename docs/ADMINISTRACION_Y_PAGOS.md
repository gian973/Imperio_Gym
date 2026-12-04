# Administración, clases y Mercado Pago

## Roles y pantallas

- `ADMIN`: `/admin` muestra el resumen; `/admin/coaches` permite crear, consultar, editar y eliminar coaches; `/admin/clientes` permite buscar clientes y revisar membresías; `/admin/pagos` muestra órdenes y resultados verificados.
- `COACH`: `/coach` muestra sus clases y asistentes; `/coach/disponibilidad` permite registrar y eliminar bloques propios. No accede a clientes ajenos, pagos ni gestión del equipo.
- `MEMBER`: `/clases` muestra clases publicadas y reservas propias; `/pagos` muestra sus pagos. El alta pública siempre crea un socio.
- `/gestion/horarios` permite a administradores organizar todas las clases y a coaches gestionar únicamente las propias. Se puede editar nombre y cupo con reservas existentes; para cambiar coach, sala, fecha u horas hay que cancelar la clase y crear otra.

Eliminar un coach aplica una baja lógica: se bloquea su acceso y se conserva el historial. No puede eliminarse ni desactivarse mientras tenga clases futuras; antes se deben reasignar o cancelar. La desactivación y los cambios de correo también invalidan el uso de sesiones anteriores al recibir su siguiente petición.

## Disponibilidad y reservas

La disponibilidad se registra por fecha y bloque horario, en hora de Lima. Las clases deben estar contenidas en un bloque del coach. Se rechazan cruces del mismo coach o de la misma sala; el nombre de sala se compara sin distinguir mayúsculas y normalizando espacios. Dos clases adyacentes están permitidas. Las clases antiguas sin coach permanecen en la agenda para su actualización, pero no se publican a socios.

Solo se puede reservar una clase futura si el socio tiene membresía activa tanto hoy como en la fecha de la clase. Se rechazan reservas superpuestas del mismo socio y clases completas. Repetir una reserva confirmada es idempotente. Cancelarla libera el cupo; cancelar una clase cancela sus reservas. No se registran asistencias físicas ni se añaden reservas automáticas al comprar un plan.

Las escrituras de agenda, disponibilidad, equipo, reservas y acreditación de pagos se serializan con un bloqueo pesimista de una fila compartida. Este enfoque prioriza consistencia para un gimnasio pequeño y funciona con varias instancias sobre la misma base de datos. Las consultas HTTP a Mercado Pago ocurren fuera de ese bloqueo. Los límites, claves foráneas y unicidad también se aplican en la base de datos. No debe modificarse la agenda mediante SQL externo, porque el control de cruces lo realiza el servicio transaccional.

## Configurar Mercado Pago

Para desplegar y conectar el proveedor, sigue la [guía de Render y Mercado Pago](RENDER_MERCADOPAGO.md).

### Probar una tarjeta en localhost

Ejecuta el JAR con `java -jar target/imperio-gym-1.0.0.jar --spring.profiles.active=local,payment-test`.
Este perfil explícito habilita el simulador local y desactiva la conexión a Mercado Pago.
El servidor genera automáticamente una clave interna efímera de firma y usa identificadores
ficticios de vendedor y aplicación. No son credenciales válidas de Mercado Pago.

Registra una cuenta, selecciona un plan y pulsa **Continuar al pago** en el resumen.
El servidor prepara una única orden pendiente y redirige directamente a la pasarela.
Elige tarjeta de crédito o débito y completa los datos. **Mi cuenta** permite retomar pagos pendientes.
Usa Mastercard `5031 7557 3453 0604`, CVV `123`, vencimiento `11/30` (o un mes futuro
para este simulador local), y titular `APRO` para aprobar o `FUND`/`OTHE` para rechazar.
También se acepta la tarjeta ficticia Visa `4009 1753 3280 6176`, con el mismo CVV y vencimiento.
Los datos de prueba se entregan al operador y no se muestran en el formulario del cliente.
El servidor valida los datos y no almacena número ni CVV.
La aprobación activa únicamente la membresía de la base local; no hay cobro real y el comprobante
es de demostración, sin validez tributaria. El perfil local pierde sus datos al reiniciarse.

Para probar contra el proveedor, inicia sin `payment-test` y configura las credenciales oficiales
obtenidas en tu propia aplicación de Mercado Pago. Este repositorio no crea cuentas ni tokens
oficiales del proveedor. Las tarjetas publicadas se consultan en
[pruebas de Checkout Pro](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/integration-test/test-purchase-with-card).

La integración utiliza **Checkout Pro con Orders API**. El servidor crea la orden con `POST /v1/orders` y el usuario paga en el checkout alojado por Mercado Pago; la aplicación no recopila tarjetas.

1. Crear una aplicación de Checkout Pro y obtener credenciales del entorno elegido. Empezar con cuentas y credenciales de prueba de esa aplicación.
2. Configurar estas variables exclusivamente en el proceso del servidor o en Render:

| Variable | Valor |
| --- | --- |
| `MERCADOPAGO_ACCESS_TOKEN` | Access Token privado del vendedor |
| `MERCADOPAGO_WEBHOOK_SECRET` | Firma secreta generada al configurar Webhooks |
| `MERCADOPAGO_SELLER_ID` | ID del vendedor que recibirá el importe (`user_id`) |
| `MERCADOPAGO_APPLICATION_ID` | ID de la aplicación (`integration_data.application_id`) |
| `PUBLIC_BASE_URL` | URL pública HTTPS del portal, sin barra final |
| `MERCADOPAGO_ENABLED` | `true` cuando la configuración esté completa |

3. En Mercado Pago, configurar el webhook de **Order (Mercado Pago)** para `https://TU-DOMINIO/webhooks/mercadopago`. Se aceptan las notificaciones `order` y `orders_v2`. La configuración se realiza en la aplicación de Mercado Pago: no basta con configurar las URLs de retorno.
4. Reiniciar el servicio y comprobar que el panel indica que Mercado Pago está habilitado. `localhost` no es accesible para las notificaciones del proveedor; para probarlas se necesita una URL pública HTTPS o un túnel HTTPS configurado por el operador.
5. Desde una cuenta de socio, seleccionar el plan y pulsar **Continuar al pago** en el resumen. Se abre directamente el checkout oficial. Mi cuenta permite retomar pagos pendientes. Volver del checkout no acredita nada por sí solo.
6. Probar pago aprobado, pendiente, rechazado, importe incorrecto, moneda incorrecta, firma inválida, repetición del mismo evento y reembolso. Confirmar el resultado real en Mercado Pago y en la base de datos antes de habilitar cobros de producción.

Spring Boot no carga `.env` por sí solo. El Blueprint conserva `MERCADOPAGO_ENABLED=false` hasta que el operador configure las credenciales y habilite la integración.

### Verificación y acreditación

La clave solicitada para validar la comunicación es la **firma del webhook**, no una contraseña ni un código para el cliente. El endpoint comprueba `x-signature` mediante HMAC-SHA256 y comparación en tiempo constante, usando `data.id` y `x-request-id`. Después consulta `GET /v1/orders/{id}` con el Access Token del servidor. La firma por sí sola no acredita un pago.

Antes de activar o renovar se verifican la referencia UUID propia, el ID de la orden, el vendedor, la aplicación, la moneda `PEN`, el importe total y el importe acreditado. Solo `status=processed` con `status_detail=accredited` concede la membresía. El UUID persistido se reutiliza como `X-Idempotency-Key` en reintentos de creación; un timeout no genera un nuevo intento de cobro. No cambies el contenido ni la configuración de un intento incierto para crear otro cobro: primero concilia esa misma orden con el proveedor.

Las notificaciones repetidas no extienden dos veces la membresía. Los eventos con firma válida se vuelven a consultar aunque sean antiguos, para admitir reintentos del proveedor; su contenido no se usa como estado de pago. El botón de consulta del socio vuelve a comprobar el estado en el servidor como alternativa si el webhook tarda. La página consulta el estado local durante dos minutos para mostrar automáticamente la actualización recibida.

Una compra acreditada inicia su vigencia en la fecha de Lima del procesamiento. Si ya existe una membresía activa, el periodo adquirido se añade al vencimiento actual. La fecha de fin es inclusiva. La orden conserva la instantánea de importe, meses y periodo acreditado; la solicitud pendiente se consume y su historial queda en `payment_orders`, lo que permite compras futuras del mismo plan.

Pagos cancelados o fallidos no activan acceso. Un reembolso o contracargo de una orden ya acreditada suspende la membresía y cancela reservas futuras de forma conservadora; la conciliación de derechos procedentes de otros pagos requiere revisión operativa. El panel consulta pagos, pero no inicia reembolsos ni envía correos o WhatsApp. No hay un botón de aprobación manual que sustituya a Mercado Pago.

## Verificación incluida y límites

Las pruebas automáticas cubren permisos, CRUD, disponibilidad, cruces, cambios con reservas, cupos y creación/reserva simultáneas. Las pruebas de Mercado Pago sustituyen exclusivamente el cliente HTTP en pruebas para comprobar firma, correlación, acreditación, renovaciones idempotentes y reembolsos. Sin credenciales no se puede afirmar que se realizó una compra en el entorno real o de prueba del proveedor.

El perfil `local` mantiene datos en memoria; detenerlo elimina cuentas y horarios. En producción se usa PostgreSQL y se aplican las migraciones V6/V7, incluidas las restricciones y RLS de las tablas nuevas. Las tablas no se exponen a la Data API pública.

Fuentes oficiales: [crear una orden de Checkout Pro](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/create-order), [configurar las notificaciones](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/notifications), [estados de la orden](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/payment-management/status/order-status) y [URLs de retorno](https://www.mercadopago.com.pe/developers/es/docs/checkout-pro-orders/web-integration/configure-back-urls).
