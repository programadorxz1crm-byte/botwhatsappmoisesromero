
@echo off

echo =================================================
echo      COMPILANDO LA APLICACION AUTOSENDER...
echo =================================================
echo.
echo Esto puede tardar unos minutos. Por favor, espera.
echo.

REM Ejecuta el comando de compilacion de Gradle
call .\gradlew.bat assembleDebug

REM Comprueba si el comando anterior tuvo exito
if %errorlevel% == 0 (
    echo.
    echo.    
    echo  ***************************************************
    echo  *                                                 *
    echo  *      ¡EXITO! El archivo APK ha sido generado.     *
    echo  *                                                 *
    echo  ***************************************************
    echo.
    echo Tu archivo se encuentra en la carpeta:
    echo app\build\outputs\apk\debug
    echo.
    echo Abriendo la carpeta por ti...
    
    REM Abre el explorador de archivos en la ubicacion del APK
    explorer app\build\outputs\apk\debug

) else (
    echo.
    echo.
    echo  !!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!
    echo  !                                                 !
    echo  !      ERROR: La compilacion ha fallado.          !
    echo  !                                                 !
    echo  !!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!
    echo.
    echo Por favor, asegurate de tener Android Studio instalado.
    echo Abre el proyecto al menos una vez en Android Studio para que descargue
    echo las herramientas necesarias y luego vuelve a ejecutar este script.
)

echo.
pause
