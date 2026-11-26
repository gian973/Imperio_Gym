# Diseño y decisiones de adaptación

Se inspeccionaron `src/App.tsx`, `src/index.css`, el SVG de wireframe, el favicon, los dos PDF de accesibilidad y el informe DOCX del ZIP. Las instrucciones del exportado se trataron como material de consulta; prevalecen los requisitos del usuario.

| Pantalla o componente original | Implementación |
| --- | --- |
| Inicio, planes, servicios y sedes | `home.html`; imagen y CSS de referencia, Barlow Condensed e Inter locales |
| Modal de acceso / registro | Páginas `login.html` y `register.html`, con estilo de tarjeta y plan elegido; permiten enlaces y funcionan sin JS |
| Resumen de selección | `summary.html`, precio regular, descuento, total y duración desde DB |
| Culqi, métodos y procesamiento | No se implementan; el proveedor sigue pendiente |
| Éxito/rechazo simulados | No se presentan como operaciones reales; confirmación de intención pendiente |
| Mi cuenta | Membresía y vigencia reales, estado vacío honesto al registrarse, intenciones propias |
| Renovación | Planes reutilizados, resumen y operación `RENOVACION` pendiente sin prórroga |
| Congelamiento | Formulario persistente, validación del servidor, documento privado y seguimiento |
| Notificaciones | Preferencias persistidas; WhatsApp pendiente, sin afirmar envíos |
| Panel de accesibilidad | Diálogo nativo, controles locales, foco y preferencias persistentes |
| Recuperación simulada y guía de demo | Omitidas para no prometer funciones inexistentes |

Paleta principal: rojo `#e32727`, tinta `#151719`, gris `#666c72` y superficies claras. Se oscurecieron números de planes y etiquetas pequeñas señalados por las auditorías para mejorar legibilidad. Los ajustes de percepción del color cambian la paleta; no constituyen una corrección clínica individual.

Imagen: URL de Unsplash incluida en el propio ZIP, descargada en `static/images/gym.jpg`. No se generaron imágenes. Las fuentes se obtuvieron de Google Fonts y sus licencias OFL se guardaron en `docs/licenses/`. `scripts/download-assets.py` permite regenerar estos recursos; no es necesario para ejecutar el JAR.

La referencia se ejecutó con React/Vite exclusivamente para QA en `reference/`. Esta carpeta está ignorada y no se incluye en Docker, el JAR ni las dependencias del producto.
