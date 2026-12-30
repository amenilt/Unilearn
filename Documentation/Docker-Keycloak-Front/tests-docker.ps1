# Tests de l'application multi-conteneurs (docker compose up -d deja lance)
$gw = "http://localhost:8090"; $kc = "http://localhost:8180/realms/unilearn/protocol/openid-connect/token"
$tmp = Join-Path $env:TEMP "dk-body.json"
function Token($u, $p) {
  (curl.exe -s -X POST $kc -d "grant_type=password" -d "client_id=unilearn-front" -d "username=$u" -d "password=$p" | ConvertFrom-Json).access_token
}
function Call($titre, $m, $url, $tok, $obj) {
  Write-Host "`n=== $titre ===" -ForegroundColor Cyan; Write-Host "$m $url"
  $h = @(); if ($tok) { $h = @("-H", "Authorization: Bearer $tok") }
  if ($obj) { ($obj | ConvertTo-Json -Compress) | Out-File -Encoding ascii $tmp
    $o = curl.exe -s -w "`n[HTTP %{http_code}]" -X $m $url @h -H "Content-Type: application/json" --data-binary "@$tmp" }
  else { $o = curl.exe -s -w "`n[HTTP %{http_code}]" -X $m $url @h }
  Write-Host $o; return ($o -split "`n")[0]
}

Write-Host "=== Conteneurs ===" -ForegroundColor Cyan
docker compose ps --format "{{.Name}} | {{.Status}}"
Write-Host "`n=== Services inscrits dans Eureka ===" -ForegroundColor Cyan
(curl.exe -s -H "Accept: application/json" http://localhost:8761/eureka/apps | ConvertFrom-Json).applications.application | % { $_.name + " : " + ((@($_.instance) | % { $_.hostName + ":" + $_.port.'$' + "=" + $_.status }) -join ", ") }

Call "1. Sans jeton via la Gateway (attendu 401)" GET "$gw/api/claims" $null | Out-Null
$etu = Token "etu-001" "password"; $etu2 = Token "etu-002" "password"; $ens = Token "ens-010" "password"
Write-Host "`nJeton Keycloak etu-001 : $($etu.Substring(0,40))..."
Call "2. Avec le jeton de etu-001 (attendu 200)" GET "$gw/api/claims?studentId=etu-001" $etu | Out-Null
Call "3. Cours (MS1 + PostgreSQL) via la Gateway" GET "$gw/api/courses" $etu | Out-Null
$c = Call "4. etu-002 depose une reclamation (MS3 + MySQL, Feign vers MS1 et MS-ETUDIANTS)" POST "$gw/api/claims" $etu2 @{ studentId="etu-002"; courseId=2; subject="Video du chapitre 4 coupee"; description="La video s'arrete a 10 minutes" } | ConvertFrom-Json
if (-not $c.id) { Write-Host "(reclamation deja creee lors d'un test precedent : donnees conservees dans le volume MySQL)"; $c = @((curl.exe -s "$gw/api/claims?studentId=etu-002&courseId=2" -H "Authorization: Bearer $etu2" | ConvertFrom-Json))[0] }
$next = @{ OPEN="IN_PROGRESS"; IN_PROGRESS="RESOLVED" }[$c.status]; if (-not $next) { $next = "IN_PROGRESS" }
Call "5. etu-002 essaie de changer le statut (attendu 403 : role STUDENT)" PATCH "$gw/api/claims/$($c.id)/status" $etu2 @{ status="IN_PROGRESS" } | Out-Null
Call "6. ens-010 (TEACHER) fait avancer le statut (attendu 200 + message RabbitMQ)" PATCH "$gw/api/claims/$($c.id)/status" $ens @{ status=$next } | Out-Null
Start-Sleep 3
Call "7. Notifications de etu-002 dans MS5 (MongoDB), recues par RabbitMQ" GET "$gw/api/notifications/etu-002" $etu2 | Out-Null
Call "8. Profil joueur : MS5 appelle MS3 (fair-play)" GET "$gw/api/players/etu-001/profile" $etu | Out-Null
Call "9. Front Angular (conteneur nginx)" GET "http://localhost:4300/" $null | Select -First 0
Call "10. Front -> /api -> Gateway (proxy nginx)" GET "http://localhost:4300/api/courses" $etu | Out-Null
