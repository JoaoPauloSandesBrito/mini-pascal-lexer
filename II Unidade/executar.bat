@echo off
setlocal
pushd "%~dp0" || exit /b 1
where java.exe >nul 2>nul
if errorlevel 1 (
  echo Java desktop 17 ou superior nao foi encontrado no PATH.
  if "%~1"=="" pause
  popd
  exit /b 1
)
java -jar "dist\MiniPascal.jar" %*
set "MINIPASCAL_RC=%ERRORLEVEL%"
if not "%MINIPASCAL_RC%"=="0" if "%~1"=="" pause
popd
endlocal & exit /b %MINIPASCAL_RC%
