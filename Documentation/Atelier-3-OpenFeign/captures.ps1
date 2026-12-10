# Genere les captures de l'atelier 3 avec des appels REELS (Chrome headless)
$d = Split-Path -Parent $MyInvocation.MyCommand.Path
$chrome = "C:\Program Files\Google\Chrome\Application\chrome.exe"
$tmp = Join-Path $env:TEMP "cap-body.json"

function Shot($url, $png, $w = 1400, $h = 900) {
    & $chrome --headless=new --disable-gpu --hide-scrollbars "--window-size=$w,$h" "--screenshot=$d\$png" $url 2>$null | Out-Null
    Start-Sleep 2
}

function Post($json) {
    $json | Out-File -Encoding ascii $tmp
    return (curl.exe -s -w "`n[HTTP %{http_code}]" -X POST http://localhost:8083/api/claims -H "Content-Type: application/json" --data-binary "@$tmp")
}

function Page($file, $title, $blocks) {
    $html = "<html><head><meta charset='utf-8'><style>body{background:#1e1e1e;color:#d4d4d4;font:15px Consolas,monospace;padding:20px}" +
            "h2{color:#4ec9b0;font-family:Segoe UI}.cmd{color:#dcdcaa}.ok{color:#6a9955;font-weight:bold}.ko{color:#f48771;font-weight:bold}" +
            "pre{white-space:pre-wrap;word-break:break-all;background:#252526;padding:12px;border-left:4px solid #569cd6}</style></head><body><h2>$title</h2>$blocks</body></html>"
    [IO.File]::WriteAllText("$d\$file", $html, [Text.Encoding]::UTF8)
}

function Esc($s) { [System.Net.WebUtility]::HtmlEncode(($s -join "`n")) }

# 1) Dashboard Eureka
Shot "http://localhost:8761" "eureka-atelier3.png" 1400 1000

# 2) POST reussi (201) puis 409 (meme etudiant, meme cours)
$body = '{"studentId":"etu-002","courseId":2,"subject":"Exercice corrige faux","description":"La correction de l exercice 3 est erronee.","incidentDate":"2026-12-05"}'
$r1 = Post $body
$r2 = Post $body
$c = "http://localhost:8083/api/claims"
Page "post-201.html" "Atelier 3 - POST reussi (201 Created) : regles 1 a 5 respectees" ("<p class='cmd'>POST $c</p><pre>" + (Esc $body) + "</pre><p class='ok'>Reponse :</p><pre>" + (Esc $r1) + "</pre>")
Page "post-409.html" "Atelier 3 - meme etudiant, meme cours : 409 Conflict (regle 4)" ("<p class='cmd'>POST $c (2e fois)</p><pre>" + (Esc $body) + "</pre><p class='ko'>Reponse :</p><pre>" + (Esc $r2) + "</pre>")
Shot "file:///$d/post-201.html" "post-201.png" 1300 520
Shot "file:///$d/post-409.html" "post-409.png" 1300 420

# 3) Round robin Feign entre MS1-COURS 8081 et 8091
$rr = 1..6 | % { $j = curl.exe -s http://localhost:8083/api/claims/remote/courses/1 | ConvertFrom-Json; "appel $_ -> servedBy = $($j.servedBy)" }
Page "round-robin.html" "Bonus - Feign + LoadBalancer : round robin entre 2 instances de MS1-COURS" ("<p class='cmd'>6 x GET http://localhost:8083/api/claims/remote/courses/1</p><pre>" + (Esc $rr) + "</pre>")
Shot "file:///$d/round-robin.html" "round-robin-ms1.png" 1100 420
$rr | Out-File -Encoding utf8 "$d\resultats-round-robin.txt"

# 4) Lignes Feign dans la console de MS3
$logs = Get-Content "$d\logs-feign-ms3.txt"
Page "logs-feign.html" "Test 6 - appels Feign visibles dans la console de MS3 (nom Eureka, pas d'IP)" ("<pre>" + (Esc $logs) + "</pre>")
Shot "file:///$d/logs-feign.html" "logs-feign-ms3.png" 1100 520

# 5) Test 503
$t503 = Get-Content "$d\resultats-test-503.txt"
Page "test-503.html" "Test 5 - MS-ETUDIANTS arrete : 503 Service Unavailable" ("<pre>" + (Esc $t503) + "</pre>")
Shot "file:///$d/test-503.html" "test-503.png" 1300 480

Remove-Item "$d\*.html"
Get-ChildItem "$d\*.png" | Select Name, Length
