@echo off
title May Ban Trai Cay Tu Dong - Java App
cd /d "%~dp0"
if not exist "target\fruit-vending-machine.jar" (
    echo Chua co file JAR. Hay chay "mvn clean package" truoc!
    pause
    exit /b 1
)
java -jar target\fruit-vending-machine.jar
pause
