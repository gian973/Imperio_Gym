# Validaciones y pantallas

- `/registro`: correo, contraseña de 8–64 caracteres (máximo 72 bytes UTF-8), mayúscula ASCII, minúscula ASCII, número o símbolo y confirmación exacta. La fortaleza indica el cumplimiento de estos requisitos.
- `/seguridad`: exige sesión y contraseña actual; valida la nueva contraseña y su confirmación. Tras guardar, cierra la sesión actual y pide iniciar sesión otra vez.
- `/gestion/horarios`: accesible solo a `ADMIN` y `COACH`. Permite programar y listar clases con fecha, inicio, fin y cupo máximo. La clase debe terminar después del inicio en el mismo día; el cupo es un entero positivo de 32 bits. Incluye asignación de coach, disponibilidad y reservas. Consulta las reglas ampliadas en [ADMINISTRACION_Y_PAGOS.md](ADMINISTRACION_Y_PAGOS.md).

El módulo `/js/validation.js` muestra mensajes bajo los campos, actualiza `aria-invalid`, anuncia cambios con `aria-live="polite"`, ofrece botones de ojo y bloquea envíos inválidos. Sin JavaScript, siguen activos los atributos HTML y la validación del servidor. Las contraseñas nunca se vuelven a insertar en los formularios tras un error.

Los controladores usan `@Valid` y `BindingResult`, con comprobación adicional de coincidencia y orden de horas. Los conflictos de correo se informan al enviar, debajo del campo; no se expone un endpoint de consulta de cuentas. La restricción única de correo y los `CHECK` de horarios/cupos también se aplican en la base de datos.

## Habilitar personal

Las cuentas nuevas siempre reciben `MEMBER`; el registro ignora cualquier rol enviado por el navegador. Un operador autorizado de la base de datos debe asignar el rol a una cuenta existente, usando su correo normalizado:

```sql
UPDATE gym.members SET role = 'ADMIN' WHERE email = 'correo-del-administrador@dominio.com';
-- Para un entrenador, usar 'COACH'. Para revocar el acceso, usar 'MEMBER'.
```

Después de cambiar un rol, cerrar sesión y volver a entrar para que Spring Security cargue los permisos nuevos. No hay cuentas de personal ni contraseñas predeterminadas. El perfil local usa una base en memoria: las cuentas, los roles y los horarios locales desaparecen al reiniciar. En producción se conservan en PostgreSQL.

Las migraciones V4 y V5 añaden roles, horarios y protección de la tabla en PostgreSQL. V3 permanece reservada para la migración existente de privacidad.

## Verificación

`mvn verify` incluye pruebas de contraseñas débiles, confirmación ausente/distinta, límite UTF-8, registro válido con 8 caracteres, correo duplicado, cambio de contraseña, acceso por roles, CSRF y rechazo de horas/cupos inválidos sin depender de JavaScript.
