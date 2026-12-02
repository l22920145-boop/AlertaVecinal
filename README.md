# AlertaVecinal

Aplicación Android para reportar incidencias ciudadanas con ubicación y fotografía. Proyecto integrador de Desarrollo de Aplicaciones Móviles, unidad de Persistencia de Datos.

## Arquitectura

```mermaid
graph TD
    P[Compose y ViewModel] --> D[Dominio]
    A[Repositorios] --> D
    I[Koin] --> P
    I --> A
    A --> R[Room]
    A --> DS[DataStore]
    A --> S[Supabase Auth, PostgreSQL y Storage]
    A --> W[WorkManager]
```

- `domain`: modelos, contratos y casos de uso.
- `data`: persistencia local, API REST y sincronización.
- `di`: configuración de Koin.
- `presentation`: pantallas Compose y ViewModel.

## Ejecución

1. Abrir el proyecto en Android Studio con SDK 35 y JDK 17 o compatible.
2. Configurar `SUPABASE_URL` y `SUPABASE_KEY` (clave publishable) en `local.properties`.
3. Configurar en Supabase las tablas `incidents`, `votes`, la función `confirm_incident`, autenticación por correo y el bucket privado `evidence` con RLS. El archivo `supabase/schema.sql` contiene el esquema para un proyecto nuevo.
4. Sincronizar Gradle y ejecutar la app `AlertaVecinal Nube`.

No se necesita Firebase Emulator Suite para esta variante. La aplicación utiliza HTTPS. El identificador de instalación es `com.alertavecinal.app.supabase` para conservar separada la versión original de Firebase. No se migran usuarios ni reportes de Firebase.

## Persistencia

Room conserva reportes locales; WorkManager programa el envío de pendientes cuando hay conexión. DataStore guarda las preferencias. Supabase almacena incidencias, votos y evidencia JPEG en un bucket privado. Las fotografías se consultan con el token del usuario; se guarda una copia en caché cuando es posible. La consulta remota se actualiza periódicamente mientras se usa la pantalla con ubicación.

## Pruebas

La versión de Firebase en la rama main fue comprobada con un dispositivo físico y cuatro pruebas unitarias aprobadas. La variante Supabase requiere repetir la compilación, pruebas unitarias, pruebas funcionales y la demostración entre dos dispositivos. No se consideran aprobadas hasta verificar los resultados.

## Institución

Instituto Tecnológico del Valle de Oaxaca. Ingeniería en Informática.
