# Tests de l'atelier 3 (OpenFeign) - a lancer quand Eureka, MS1-COURS, MS-ETUDIANTS et MS3 sont UP
# Usage : powershell -ExecutionPolicy Bypass -File tests-atelier3.ps1
$ms3 = "http://localhost:8083/api/claims"
$ms1 = "http://localhost:8081/api/courses"
$tmp = Join-Path $env:TEMP "atelier3-body.json"

function Call($titre, $methode, $url, $json) {
    Write-Host ""
    Write-Host "=== $titre ===" -ForegroundColor Cyan
    Write-Host "$methode $url"
    if ($json) {
        Write-Host "Corps : $json"
        $json | Out-File -Encoding ascii $tmp
        $out = curl.exe -s -w "`n[HTTP %{http_code}]" -X $methode $url -H "Content-Type: application/json" --data-binary "@$tmp"
    } else {
        $out = curl.exe -s -w "`n[HTTP %{http_code}]" -X $methode $url
    }
    Write-Host $out
}

Call "Demo : MS3 -> Feign -> MS-ETUDIANTS" GET "$ms3/remote/students/etu-001"
Call "Demo : MS3 -> Feign -> MS1-COURS" GET "$ms3/remote/courses/1"

Call "Test 1 : reclamation avec etudiant et cours existants (attendu 201)" POST $ms3 '{"studentId":"etu-003","courseId":2,"subject":"Video coupee","description":"La video du chapitre 4 s arrete a 10 min.","incidentDate":"2026-12-01"}'
Call "Test 2 : meme etudiant, meme cours, 2e fois (attendu 409)" POST $ms3 '{"studentId":"etu-003","courseId":2,"subject":"Encore","description":"Deuxieme essai"}'

Call "Fermer le cours 2 sur MS1" PATCH "$ms1/2/availability?available=false"
Call "Test 3 : reclamation sur un cours ferme (attendu 409)" POST $ms3 '{"studentId":"etu-001","courseId":2,"subject":"Cours ferme","description":"Test regle 3"}'
Call "Rouvrir le cours 2 sur MS1" PATCH "$ms1/2/availability?available=true"

Call "Test 4 : etudiant inexistant (attendu 404)" POST $ms3 '{"studentId":"etu-999","courseId":1,"subject":"Inconnu","description":"Test regle 1"}'
Call "Test 4b : cours inexistant (attendu 404)" POST $ms3 '{"studentId":"etu-001","courseId":99,"subject":"Cours inconnu","description":"Test regle 2"}'
Call "Test 5 : date dans le futur (attendu 400)" POST $ms3 '{"studentId":"etu-002","courseId":2,"subject":"Futur","description":"Test regle 5","incidentDate":"2030-01-01"}'

Call "GET enrichi : reclamation 1 + etudiant + cours (2 appels Feign)" GET "$ms3/1"
Call "Liste filtree par cours (courseId=1)" GET "$ms3`?courseId=1"
