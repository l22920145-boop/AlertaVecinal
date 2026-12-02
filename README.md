
# AlertaVecinal

## Descripción

Aplicación móvil desarrollada en Android Studio para el reporte y seguimiento de incidencias ciudadanas mediante geolocalización y evidencia fotográfica.

Proyecto integrador de la materia Desarrollo de Aplicaciones Móviles, correspondiente a la unidad de Persistencia de Datos.

## Tecnologías utilizadas

- Kotlin
- Jetpack Compose
- Clean Architecture
- Firebase Authentication
- Firebase Firestore
- Firebase Storage
- Room Database
- Jetpack DataStore
- Koin
- WorkManager
- OpenStreetMap
- JUnit

## Funcionalidades

- Registro e inicio de sesión.
- Localización mediante GPS.
- Visualización de incidencias en el mapa.
- Creación de reportes con fotografías.
- Confirmación de incidencias por otros usuarios.
- Restricción de votos duplicados.
- Seguimiento de reportes.
- Almacenamiento local de datos.
- Creación de reportes sin conexión.
- Sincronización automática.
- Configuración de preferencias.

## Arquitectura del proyecto

```mermaid
graph TD
    P[Presentation] --> D[Domain]
    A[Data] --> D
    I[DI - Koin] --> P
    I --> A
    I --> D
    A --> R[Room Database]
    A --> DS[DataStore]
    A --> F[Firebase]
    A --> W[WorkManager]
```

El proyecto se encuentra organizado en cuatro paquetes:

- domain: modelos, interfaces y casos de uso.
- data: almacenamiento local y remoto.
- presentation: interfaces y ViewModel.
- di: configuración de dependencias.

## Instalación y ejecución

1. Clonar el repositorio.
2. Abrir el proyecto en Android Studio.
3. Configurar Android SDK 35 y JDK 17 o compatible.
4. Sincronizar las dependencias de Gradle.
5. Instalar Firebase CLI.
6. Iniciar Firebase Emulator Suite.
7. Ejecutar la aplicación en un dispositivo Android.

## Configuración de Firebase

Instalar las herramientas de Firebase:

```bash
npm install -g firebase-tools
```

Iniciar los servicios locales:

```bash
firebase emulators:start --project demo-alertavecinal
```

Para utilizar un dispositivo físico mediante USB:

```bash
adb reverse tcp:9099 tcp:9099
adb reverse tcp:8080 tcp:8080
adb reverse tcp:9199 tcp:9199
```

El archivo Modules.kt está configurado para utilizar la dirección 127.0.0.1 mediante la conexión USB.

Para utilizar Firebase en la nube se requiere registrar la aplicación, agregar el archivo google-services.json en la carpeta app, establecer useEmulators=false y configurar los servicios y reglas de seguridad correspondientes.

## Pruebas realizadas

- Registro y autenticación de usuarios.
- Creación de reportes.
- Almacenamiento de fotografías.
- Validación de voto único.
- Actualización de estados.
- Persistencia de preferencias.
- Funcionamiento sin conexión.
- Sincronización de reportes.
- Restricción de acceso sin autenticación.

## Pruebas unitarias

Se ejecutaron cuatro pruebas unitarias correspondientes a los casos de uso del dominio y al ViewModel.

Resultados:

- Pruebas ejecutadas: 4
- Pruebas aprobadas: 4
- Pruebas fallidas: 0

## Estado del proyecto

Aplicación funcional y comprobada en un dispositivo físico utilizando Firebase Emulator Suite.

## Institución

Instituto Tecnológico del Valle de Oaxaca.

Ingeniería en Informática.
