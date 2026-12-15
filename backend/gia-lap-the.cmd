@echo off
rem Chay cong cu gia lap the. Backend phai dang chay (cong 8080) va da cau hinh ktx.keys.
chcp 65001 >nul
cd /d "%~dp0"
set "MVN=C:\NetBeans-25\netbeans\java\maven\bin\mvn.cmd"
set "JAR=target\ktx-backend-0.1.0-SNAPSHOT.jar"
echo Dang build cong cu...
call "%MVN%" -o -B -q package -DskipTests
if errorlevel 1 (
  echo Build loi. Hay Build du an trong NetBeans roi thu lai.
  exit /b 1
)
java -Dstdout.encoding=UTF-8 -Dloader.main=vn.kma.ktx.tools.CardSimulatorMenu -cp %JAR% org.springframework.boot.loader.launch.PropertiesLauncher %*
