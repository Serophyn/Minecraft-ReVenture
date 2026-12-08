@echo off
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-8.0.482.8-hotspot"
set "PATH=%JAVA_HOME%\bin;%SystemRoot%\system32;%SystemRoot%"
runtime\bin\python\python_mcp runtime\reobfuscate.py -a %*
pause
