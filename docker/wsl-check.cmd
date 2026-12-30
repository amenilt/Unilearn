@echo off
wsl.exe -e bash /mnt/c/Users/21628/Unilearn/docker/wsl-check.sh
echo == Depuis Windows >> "%~dp0wsl-check.log"
for %%p in (8761 8080 8180 15672) do (
  for /f %%c in ('curl.exe -s -o NUL -m 5 -w "%%{http_code}" http://localhost:%%p/') do echo %%p -^> %%c >> "%~dp0wsl-check.log"
)
type "%USERPROFILE%\.wslconfig" >> "%~dp0wsl-check.log" 2>nul
echo.
echo  NE FERMEZ PAS CETTE FENETRE : elle garde WSL et Docker allumes.
wsl.exe -e sleep infinity
