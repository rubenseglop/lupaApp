# Lupa

Aplicación Android minimalista para utilizar la cámara del teléfono como lupa digital. Interfaz oscura, sin publicidad, cuentas, compras ni suscripciones.

## Funciones
- Imagen en directo de la cámara trasera.
- Zoom mediante deslizador y gesto de pellizco.
- Enfoque tocando la zona que se quiere observar.
- Linterna si el teléfono dispone de flash.
- Congelar y reanudar la imagen.
- Guardar fotografías en la carpeta de imágenes de Lupa.
- Mantener la pantalla encendida mientras se utiliza.
- Comprobación de nuevas versiones en GitHub Releases.

## Requisitos
- Android 8.0 (API 26) o posterior.
- Cámara trasera.
- Flash para utilizar la linterna (opcional).

## Privacidad
La cámara se utiliza para mostrar la imagen en directo y guardar una fotografía cuando el usuario lo solicita. No se necesita una cuenta. Internet se utiliza para consultar las versiones publicadas en GitHub.

## Descargar
Versión estable: **1.0.2**. [Descargar desde GitHub Releases](https://github.com/rubenseglop/lupaApp/releases).

## Actualizaciones
Al abrir la aplicación se comprueba si existe una versión estable posterior en GitHub Releases. Si la hay, se ofrece descargar el APK y abrir el instalador de Android. La instalación siempre requiere confirmación del usuario.

GitHub Actions compila, firma y publica las versiones. Incrementa versionCode y versionName en app/build.gradle.kts para cada lanzamiento.

## Firma de publicación
Lupa utiliza el certificado maestro común de las nueve aplicaciones Android. La clave privada se guarda en GitHub Actions Secrets, no en el repositorio. Secretos requeridos: SIGNING_KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS y KEY_PASSWORD. Mantén una copia de seguridad segura del keystore maestro para que futuras versiones puedan actualizar las instalaciones existentes.

## Compilar
Con JDK 17, Android SDK y Gradle:

~~~bash
gradle :app:assembleDebug
~~~

APK de depuración: app/build/outputs/apk/debug/app-debug.apk.

## Licencia

Este proyecto se distribuye bajo la **Apache License 2.0**. Consulta el archivo [LICENSE](LICENSE) para ver el texto completo.

Copyright 2026 rubenseglop.
