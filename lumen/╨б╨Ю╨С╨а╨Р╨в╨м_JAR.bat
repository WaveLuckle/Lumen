@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ============================================
echo       Lumen Visuals - сборка JAR
echo ============================================
echo.
where java >nul 2>nul
if errorlevel 1 (
  echo ОШИБКА: Java не найдена.
  echo Установи JDK 25, затем запусти этот файл снова.
  echo Скачать можно с https://adoptium.net/temurin/releases/?version=25
  pause
  exit /b 1
)
java -version 2>&1 | findstr /C:"25." >nul
if errorlevel 1 (
  echo ВНИМАНИЕ: для этого проекта нужна Java 25.
  echo Текущая версия Java может не подойти.
  echo.
  pause
  exit /b 1
)
echo Запускаю Gradle. Для первой сборки нужен интернет.
call gradlew.bat --no-daemon build
if errorlevel 1 (
  echo.
  echo СБОРКА НЕ УДАЛАСЬ. Скопируй полный текст ошибки и отправь его в ChatGPT.
  pause
  exit /b 1
)
echo.
echo ГОТОВО! Ищу созданный JAR...
if exist "build\libs\*.jar" (
  dir /b "build\libs\*.jar"
  echo Файл находится в папке build\libs
) else (
  echo Gradle завершился, но JAR в build\libs не найден.
)
pause
