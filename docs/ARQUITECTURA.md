# Arquitectura MVC por capas

El código Java se organiza bajo `src/main/java/pe/imperiogym/`:

```text
pe/imperiogym/
├── ImperioGymApplication.java
├── model/         Entidades JPA y comportamiento del dominio
├── controller/    Rutas MVC, formularios, BindingResult y respuestas HTTP
├── repository/    Interfaces públicas de Spring Data JPA
├── service/       Operaciones del negocio y transacciones
├── security/      Spring Security, autenticación, roles, CSRF y cabeceras
├── dto/           Datos de entrada de formularios con Jakarta Bean Validation
└── validation/    Restricciones de validación compartidas
```

Las vistas Thymeleaf están en `src/main/resources/templates/`. JavaScript, CSS e imágenes están en `src/main/resources/static/`. Las migraciones de la base de datos están en `src/main/resources/db/`.

El flujo de una operación es **vista → controller → service → repository → base de datos**. La respuesta vuelve al controlador, que entrega el modelo a Thymeleaf o produce la respuesta HTTP.

- Los controladores reciben la petición, validan los formularios y seleccionan la vista. No inyectan repositorios ni los obtienen desde servicios.
- Los servicios ejecutan las operaciones del negocio y delimitan las transacciones. `PortalService` gestiona cuentas, membresías, compras y solicitudes; `CoachService` gestiona el equipo y la disponibilidad; `ScheduleService` gestiona horarios; `BookingService` gestiona reservas; `PaymentService`, `PaymentFulfillmentService` y `MercadoPagoGateway` separan la consulta al proveedor de la acreditación transaccional; `StorageService` integra el almacenamiento de documentos.
- Cada repositorio tiene su propio archivo público, con las consultas y bloqueos necesarios para sus entidades.
- `SecurityConfig` aplica los permisos antes de entrar a las rutas protegidas y obtiene las credenciales mediante `MemberRepository` para construir la identidad autenticada.
- `ImperioGymApplication` permanece en el paquete raíz para que Spring detecte los componentes, repositorios y entidades de los subpaquetes.

Las pruebas de integración permanecen en `src/test/java/pe/imperiogym/`. Pueden consultar repositorios directamente para preparar datos y comprobar la persistencia; los controladores de producción solo acceden a servicios.
