# Lupa para Android

Aplicación Android minimalista de lupa con interfaz oscura. No contiene publicidad, analítica, cuentas, compras ni suscripciones. Solo usa Internet para comprobar actualizaciones oficiales en GitHub.

## Funciones

- Vista de cámara trasera en tiempo real.
- Zoom mediante deslizador y gesto de pellizco.
- Enfoque tocando la zona que se quiere leer.
- Linterna (si el teléfono dispone de flash).
- Congelar y reanudar la imagen.
- Guardar fotografías en `Imágenes/Lupa`.
- Mantiene la pantalla encendida mientras se usa.

## Requisitos

- Android Studio (versión reciente).
- JDK 17.
- Android SDK Platform 35 instalado desde el SDK Manager.
- Conexión a Internet durante la primera sincronización para descargar Gradle y dependencias.

## Abrir y compilar

1. Descomprime el ZIP.
2. Abre Android Studio y selecciona **Open**; elige la carpeta `LupaAndroid`.
3. Acepta la sincronización de Gradle e instala Android SDK 35 si Android Studio lo solicita.
4. Conecta el móvil y pulsa **Run**, o selecciona **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Android Studio generará el APK de depuración en `app/build/outputs/apk/debug/app-debug.apk`.

El proyecto usa CameraX. La primera compilación necesita descargar las dependencias de Google Maven y Maven Central.

## Privacidad

El manifiesto solicita cámara, acceso a Internet para consultar actualizaciones y permiso para iniciar el instalador de paquetes. No solicita permisos generales de almacenamiento. Las fotos se guardan únicamente cuando se pulsa Guardar.

## Identificador

- Nombre: Lupa
- Paquete: `es.rsegura.lupa`
- Versión: 1.0.1
- Android mínimo: 8.0 (API 26)


## Actualizaciones

La aplicación comprueba al abrir si existe una versión estable más reciente en las GitHub Releases del proyecto. Si encuentra una actualización, permite descargar el APK y abrir el instalador de Android. La instalación siempre requiere la confirmación del usuario.

Cada push a `main` compila el APK y publica o actualiza automáticamente la GitHub Release correspondiente a `versionName`.


### Firma de las versiones publicadas

Las Releases oficiales se firman con una clave persistente almacenada en GitHub Actions Secrets. Sin esa clave, el workflow solo genera un APK de depuración y no publica una Release, para evitar APKs que no puedan actualizarse de forma fiable.
