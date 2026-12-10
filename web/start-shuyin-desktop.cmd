@echo off
setlocal
set "HTML_PATH=%~dp0index.html"
set "HTML_URL=file:///%HTML_PATH:\=/%"
start "" msedge --app="%HTML_URL%" --window-size=1160,780
