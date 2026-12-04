# Credenciales de pago simulado — Imperio Gym

Estas credenciales son ficticias y solo funcionan en el simulador local del proyecto. No se realizan cobros reales.

## Yape

| Resultado | Celular ficticio | Código de prueba |
| --- | --- | --- |
| Aprobado | `900000001` | `111111` |
| Rechazado | `900000002` | `222222` |

## Plin

| Resultado | Celular ficticio | Código de prueba |
| --- | --- | --- |
| Aprobado | `900000003` | `333333` |
| Rechazado | `900000004` | `444444` |

Los códigos son fijos para esta simulación. No necesitas abrir Yape, Plin ni una aplicación bancaria, ni hacer transferencias.

## Tarjeta de crédito o débito

Las mismas credenciales sirven para ambos tipos de tarjeta.

| Resultado | Número de tarjeta ficticia | Titular | Vencimiento | CVV |
| --- | --- | --- | --- | --- |
| Aprobado | `5031 7557 3453 0604` | `APRO` | `12/99` | `123` |
| Rechazado | `5031 7557 3453 0604` | `FUND` | `12/99` | `123` |

## Cómo probar un pago

1. Si la aplicación está apagada, ejecuta desde la raíz del proyecto:

   ```powershell
   .\scripts\start-payment-demo.ps1
   ```

   Si ya tienes otra instancia en el puerto 8080, detenla antes de iniciar esta.

2. Abre [http://localhost:8080](http://localhost:8080).
3. Crea una cuenta o inicia sesión. Las credenciales de pago de este documento no sirven para iniciar sesión.
4. Selecciona un plan y pulsa **Continuar al pago**.
5. Elige **Yape**, **tarjeta de crédito o débito**, o **Plin**.
6. Ingresa los datos de la tabla correspondiente o usa **Cargar pago aprobado** / **Cargar pago rechazado**.
7. Pulsa **Confirmar y pagar**.

## Resultados esperados

- **Aprobado:** activa la membresía local y permite ver una boleta de demostración sin validez tributaria.
- **Rechazado:** no activa una membresía ni genera una boleta; puedes volver a intentar.
- **Datos incorrectos:** muestra un error y conserva la orden pendiente.
- **Cancelar pago:** cancela la orden sin activar una membresía.

El método utilizado aparece en **Mis pagos** y en la boleta del pago aprobado.

## Dónde están guardadas

Las credenciales se guardan en la tabla `gym.demo_payment_credentials` de la base local del proyecto. Al iniciar con los perfiles `local,payment-test`, se crean las credenciales que falten sin sobrescribir las existentes.

La base persiste en `data/payment-demo.mv.db`, junto con las cuentas y el historial de demostración. El servidor compara los datos enviados con las credenciales registradas; no almacena los datos ingresados en el formulario.

Si modificas las credenciales directamente en la base, utiliza los valores actualizados que muestra la pasarela.
