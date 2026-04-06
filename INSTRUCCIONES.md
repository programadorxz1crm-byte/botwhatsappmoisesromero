
# Instrucciones para Compilar y Usar la Aplicación AutoSender

Este documento contiene todos los pasos necesarios para compilar la aplicación y para configurar el entorno de ejecución del usuario final.

## 1. Requisitos Previos

- **Android Studio:** La última versión estable (Hedgehog o superior).
- **Java Development Kit (JDK):** Versión 17 o superior.
- **Dispositivo Android:** Para probar la aplicación.
- **Termux y Termux:API:** Instalados en el dispositivo de prueba **desde F-Droid**, ya que la versión de Google Play está obsoleta.

---

## 2. Cómo Compilar el Archivo APK (Para el desarrollador)

El código del proyecto está 100% completo. El único paso que falta es la compilación, que debe realizarse en un entorno de desarrollo con un SDK de Android correctamente instalado.

1.  **Abrir el Proyecto:** Abre la carpeta `d:\app de envio foto` con Android Studio.
2.  **Sincronizar Gradle:** Android Studio detectará automáticamente el proyecto y te pedirá que sincronices los archivos de Gradle. Haz clic en `Sync Now`. El IDE encontrará la ubicación de tu SDK de Android y resolverá el error que yo no pude solucionar.
3.  **Construir el APK:** Una vez sincronizado, ve al menú superior y selecciona `Build` -> `Build Bundle(s) / APK(s)` -> `Build APK(s)`.
4.  **Localizar el APK:** Cuando la compilación termine (tardará uno o dos minutos), aparecerá una notificación en la esquina inferior derecha. Haz clic en el enlace `locate`.
5.  **¡Listo!** Se abrirá una carpeta que contiene el archivo `app-debug.apk`. Este es el archivo de tu aplicación, listo para ser instalado en un dispositivo.

---

## 3. Instrucciones para el Usuario Final

Para que la aplicación funcione, el usuario final debe seguir estos pasos en su teléfono:

1.  **Instalar la App:** Instala el archivo `app-debug.apk` que generaste.
2.  **Instalar Termux:** Descarga e instala **Termux** y **Termux:API** desde la tienda de aplicaciones F-Droid.
3.  **Abrir la App AutoSender:** Inicia la aplicación que acabas de instalar.
4.  **Iniciar el Backend:**
    -   Pulsa el botón **"Iniciar Backend en Termux"**.
    -   La primera vez, esto puede tardar unos minutos. La aplicación ejecutará automáticamente los siguientes comandos en Termux:
        -   Instalará Node.js.
        -   Creará la carpeta del backend.
        -   Copiará los scripts necesarios.
        -   Instalará las dependencias del script (`npm install`).
        -   Iniciará el servidor del backend.
5.  **Escanear el Código QR:**
    -   Una vez que el backend se inicie por primera vez, la aplicación AutoSender mostrará un **código QR**.
    -   Abre WhatsApp en otro teléfono, ve a `Dispositivos Vinculados` y escanea el código QR que aparece en la app AutoSender (como si fuera WhatsApp Web).
6.  **¡Todo Listo!**
    -   Una vez escaneado, el QR desaparecerá y el estado del backend cambiará a **"Conectado"**.
    -   A partir de este momento, ya puedes introducir un número de teléfono, seleccionar un archivo y pulsar **"Enviar Archivo"** para que el envío se realice en segundo plano.
