@echo off
setlocal
set "BASE_DIR=%~dp0"
set "MAVEN_VERSION=3.9.9"
set "MAVEN_HOME=%BASE_DIR%.mvn\apache-maven-%MAVEN_VERSION%"
if not exist "%MAVEN_HOME%\bin\mvn.cmd" (
  where powershell >nul 2>nul
  if errorlevel 1 (
    echo 需要 PowerShell 来下载 Maven，也可以直接安装 Maven 3.9+。
    exit /b 1
  )
  echo 正在下载 Maven %MAVEN_VERSION%...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; $version='%MAVEN_VERSION%'; $base='%BASE_DIR%'; $archive=Join-Path $base ('.mvn\apache-maven-'+$version+'-bin.zip'); $url='https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/'+$version+'/apache-maven-'+$version+'-bin.zip'; Invoke-WebRequest -Uri $url -OutFile $archive; Expand-Archive -Path $archive -DestinationPath (Join-Path $base '.mvn') -Force; Remove-Item $archive"
  if errorlevel 1 exit /b 1
)
call "%MAVEN_HOME%\bin\mvn.cmd" %*
set "MVN_EXIT=%ERRORLEVEL%"
endlocal & exit /b %MVN_EXIT%
