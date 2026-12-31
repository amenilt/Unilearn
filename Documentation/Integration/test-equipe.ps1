# =====================================================================================
#  UniLearn - test de bout en bout de la plateforme commune (MS2 Ameni, MS3 Mohamed,
#  MS4 Akrem, MS5 partage, MS1 de test) : tout passe par la Gateway (8090) avec Keycloak.
#  Lancer : docker compose up -d   puis   powershell -File test-equipe.ps1
# =====================================================================================
$G = 'http://localhost:8090'; $KC = 'http://localhost:8180'
$script:ok = 0; $script:ko = 0
function Tok($u, $p) { (Invoke-RestMethod -Method Post "$KC/realms/unilearn/protocol/openid-connect/token" -Body @{grant_type='password';client_id='unilearn-front';username=$u;password=$p}).access_token }
function Call($m, $url, $tok, $body) {
  $h = @{}; if ($tok) { $h.Authorization = "Bearer $tok" }
  try {
    $a = @{ Method=$m; Uri="$G$url"; Headers=$h; UseBasicParsing=$true }
    if ($null -ne $body) { $a.Body = [Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json -Depth 8)); $a.ContentType = 'application/json; charset=utf-8' }
    $r = Invoke-WebRequest @a
    return @{ s = [int]$r.StatusCode; b = $r.Content }
  } catch {
    $msg = ''; try { $msg = (New-Object IO.StreamReader($_.Exception.Response.GetResponseStream())).ReadToEnd() } catch {}
    return @{ s = [int]$_.Exception.Response.StatusCode; b = $msg }
  }
}
function Check($name, [bool]$cond, $detail) {
  if ($cond) { $script:ok++; Write-Host "  OK  $name" -ForegroundColor Green }
  else { $script:ko++; Write-Host "  KO  $name  $detail" -ForegroundColor Red }
}
function Status($name, $r, $exp) { Check "$name -> $($r.s)" ($exp -contains $r.s) ("attendu $($exp -join '/') " + $(if ($r.b) { $r.b.Substring(0, [math]::Min(200, $r.b.Length)) })) }
function Section($t) { Write-Host "`n== $t" -ForegroundColor Cyan }

Section '1. Infrastructure (critere 6 et 9)'
$apps = ([xml](Invoke-WebRequest http://localhost:8761/eureka/apps -UseBasicParsing).Content).applications.application | ForEach-Object { $_.name }
foreach ($n in 'API-GATEWAY','MS1-COURS','MS2-QUIZ','MS3-RECLAMATIONS','MS4-FORUM','MS5-DUELS','MS6-AI','MS-ETUDIANTS') { Check "Eureka : $n UP" ($apps -contains $n) }
$down = (docker ps -a --filter 'name=unilearn' --format '{{.Names}} {{.Status}}' | Where-Object { $_ -notmatch 'atelier3' -and $_ -notmatch 'Up' })
Check "docker compose : tous les conteneurs Up" (-not $down) ($down -join '; ')

$etu = Tok 'etu-001' 'password'; $etu2 = Tok 'etu-002' 'password'; $etu3 = Tok 'etu-003' 'password'
$ens = Tok 'ens-010' 'password'; $adm = Tok 'admin' 'admin'

Section '2. Securite Keycloak (critere 7)'
foreach ($u in '/api/claims','/api/quizzes','/api/forum/questions','/api/leaderboard') { Status "sans jeton $u" (Call GET $u $null $null) @(401) }
Status 'etudiant change un statut de reclamation (MS3)' (Call PATCH '/api/claims/1/status' $etu @{ status = 'IN_PROGRESS' }) @(403)
Status 'etudiant cree un quiz (MS2)' (Call POST '/api/quizzes' $etu @{ courseId=1; title='x'; duration=1; questions=@() }) @(403, 400)

Section '3. MS2 Quiz (Ameni) + MS2 -> MS1'
$stamp = Get-Date -Format 'HHmmss'
$quiz = @{ courseId = 2; title = "Quiz demo $stamp"; duration = 10; questions = @(
  @{ text = 'Que fait lb:// dans la Gateway ?'; points = 2; options = @(@{ text = 'Demande a Eureka une instance'; correct = $true }, @{ text = 'Rien'; correct = $false }) },
  @{ text = 'Qui valide le jeton ?'; points = 2; options = @(@{ text = 'Keycloak (cles publiques)'; correct = $true }, @{ text = 'MySQL'; correct = $false }) }) }
$q = Call POST '/api/quizzes' $ens $quiz; Status 'enseignant cree un quiz (cours 2 PUBLISHED dans MS1)' $q @(200, 201)
$Q = $q.b | ConvertFrom-Json
$closed = $quiz.Clone(); $closed.courseId = 3
Status 'quiz sur un cours ferme (MS1 ARCHIVED)' (Call POST '/api/quizzes' $ens $closed) @(409)
$right = @(@{ questionId=$Q.questions[0].id; optionId=$Q.questions[0].options[0].id }, @{ questionId=$Q.questions[1].id; optionId=$Q.questions[1].options[0].id })
$half  = @(@{ questionId=$Q.questions[0].id; optionId=$Q.questions[0].options[0].id }, @{ questionId=$Q.questions[1].id; optionId=$Q.questions[1].options[1].id })
Status 'etu-001 passe le quiz (4/4)' (Call POST "/api/quizzes/$($Q.id)/submit" $etu @{ studentId='etu-001'; answers=$right }) @(200, 201)
$s3 = Call POST "/api/quizzes/$($Q.id)/submit" $etu3 @{ studentId='etu-003'; answers=$half }; Status 'etu-003 passe le quiz (2/4)' $s3 @(200, 201)
Status 'quiz de mes cours (MS2 -> MS1 enrollments)' (Call GET '/api/quizzes/my-courses' $etu3 $null) @(200)
Status 'etudiant lit tous les resultats' (Call GET "/api/quizzes/$($Q.id)/results" $etu $null) @(403)
Status 'enseignant lit tous les resultats' (Call GET "/api/quizzes/$($Q.id)/results" $ens $null) @(200)

Section '4. MS3 Reclamations (Mohamed) : Feign vers MS2 + RabbitMQ vers MS5 (critere 8)'
$c = Call POST '/api/claims/quiz-contest' $etu3 @{ studentId='etu-003'; quizId=$Q.id; reason='La question 2 avait deux reponses acceptables' }
Status 'etu-003 conteste sa note dans MS3 (MS3 -> MS2 avec son jeton)' $c @(200, 201)
$C = $c.b | ConvertFrom-Json
Status 'enseignant passe la reclamation IN_PROGRESS' (Call PATCH "/api/claims/$($C.id)/status" $ens @{ status='IN_PROGRESS' }) @(200)
Status 'enseignant passe la reclamation RESOLVED' (Call PATCH "/api/claims/$($C.id)/status" $ens @{ status='RESOLVED' }) @(200)
Start-Sleep 3
$n = Call GET '/api/notifications/etu-003' $etu3 $null
Check 'MS5 a recu claim.status.changed (notification)' ($n.b -match "#$($C.id) est passee de IN_PROGRESS a RESOLVED") ''
Check 'MS5 badge "Voix entendue" pour etu-003' ((Call GET '/api/badges/etu-003' $etu3 $null).b -match 'Voix entendue') ''
$dos = Call GET "/api/claims/dossier?studentId=etu-003&courseId=2" $ens $null
Status 'dossier MS3 (MS1 + MS2 + MS4)' $dos @(200)
$D = $dos.b | ConvertFrom-Json
Check 'dossier : MS2 disponible avec la note de etu-003' ($D.quizzes.disponible -and $D.quizzes.taken -ge 1) ''
Check 'dossier : MS4 disponible' ($D.forum.disponible) ''

Section '5. MS2 -> MS3 : contestation depuis MS2'
$s3b = Call POST "/api/quizzes/$($Q.id)/submit" $etu2 @{ studentId='etu-002'; answers=$half }
$aid = ($s3b.b | ConvertFrom-Json).id
$d = Call POST "/api/attempts/$aid/disputes" $etu2 @{ studentId='etu-002'; reason='Je pense que ma reponse 2 est juste' }
Check "contestation MS2 -> reclamation MS3 ($($d.s))" (@(201, 409) -contains $d.s) $d.b
if ($d.s -eq 409) { Write-Host "      (MS3 a refuse par sa regle 4 : etu-002 a deja une reclamation COURSE sur le cours 2 ; MS2 relaie bien 409, pas 503)" -ForegroundColor DarkYellow }
Status 'rapport du quiz (MS2 -> MS1 + MS3 + MS4)' (Call GET "/api/quizzes/$($Q.id)/report" $ens $null) @(200)

Section '6. MS4 Forum (Akrem) : RabbitMQ vers MS5'
$fq = Call POST '/api/forum/questions' $etu @{ courseId = 2; title = "Comment marche Feign ? $stamp"; body = 'Avec Eureka ?'; tags = @('feign') }
Status 'etu-001 pose une question' $fq @(201)
$FQ = $fq.b | ConvertFrom-Json
$fa = Call POST "/api/forum/questions/$($FQ.id)/answers" $etu2 @{ body = 'Feign demande l adresse a Eureka puis appelle le service.' }
Status 'etu-002 repond' $fa @(201)
$FA = $fa.b | ConvertFrom-Json
Status 'vote' (Call POST "/api/forum/answers/$($FA.id)/vote" $etu @{}) @(200)
Status 'etudiant accepte la reponse' (Call PATCH "/api/forum/answers/$($FA.id)/accept" $etu $null) @(403)
Status 'enseignant accepte la reponse' (Call PATCH "/api/forum/answers/$($FA.id)/accept" $ens $null) @(200)
Start-Sleep 3
Check 'MS5 a recu forum.answer.accepted (badge "Bon samaritain" etu-002)' ((Call GET '/api/badges/etu-002' $etu2 $null).b -match 'samaritain') ''
Status 'etudiant supprime la question' (Call DELETE "/api/forum/questions/$($FQ.id)" $etu $null) @(403)
Status 'admin supprime la question' (Call DELETE "/api/forum/questions/$($FQ.id)" $adm $null) @(204, 200)

Section '7. MS5 Duels (partage, Node.js) : MS5 -> MS2 et MS5 -> MS3 (critere 10)'
$du = Call POST '/api/duels' $etu @{ challengerId='etu-001'; opponentId='etu-003'; quizId=$Q.id }
Status 'duel cree (fair-play MS3 + questions MS2 avec jeton)' $du @(201)
$DU = $du.b | ConvertFrom-Json
$rs = Call POST "/api/duels/$($DU.id)/resolve-from-quiz" $etu $null
Status 'vainqueur decide avec les notes officielles de MS2' $rs @(200)
$RS = $rs.b | ConvertFrom-Json
Check "vainqueur = etu-001 (4/4 contre 2/4)" ($RS.winnerId -eq 'etu-001') ($rs.b)
Status 'profil joueur (points MS5 + fair-play MS3)' (Call GET '/api/players/etu-001/profile' $etu $null) @(200)

Section '7b. MS6 AI (Med Aziz, Python FastAPI) : Eureka, Keycloak, RabbitMQ, MS6 -> MS1'
Status 'sante MS6 via la Gateway' (Call GET '/api/ai/health' $null $null) @(200)
$rd = Call GET '/api/ai/health/ready' $null $null; Status "MS6 pret (PostgreSQL + RabbitMQ)" $rd @(200)
Status 'MS6 sans jeton' (Call GET '/api/ai/v1/profile/me' $null $null) @(401)
Status 'MS6 : enseignant sur une fonction etudiant' (Call PUT '/api/ai/v1/profile/me' $ens @{ interests=@('java'); goals=@(); preferences=@() }) @(403)
Status 'MS6 : profil etudiant (PostgreSQL)' (Call PUT '/api/ai/v1/profile/me' $etu @{ interests=@('microservices','Docker'); goals=@('architecture'); preferences=@() }) @(200)
$aiRes = @(@{ course_id=1; course_title='Architecture web distribuee'; assessment_id="q-$stamp-1"; score_percent=55; completed_at=(Get-Date).AddDays(-3).ToUniversalTime().ToString('o') },
           @{ course_id=2; course_title='Cours 2'; assessment_id="q-$stamp-2"; score_percent=80; completed_at=(Get-Date).ToUniversalTime().ToString('o') })
Status 'MS6 : analyse de performance' (Call POST '/api/ai/v1/analysis/results' $etu @{ results=$aiRes }) @(200)
$tk = Call POST '/api/ai/v1/analysis/tasks/performance' $etu @{ results=$aiRes }
Status 'MS6 : tache asynchrone (verifie les inscriptions dans MS1 via Eureka, puis RabbitMQ)' $tk @(202)
if ($tk.s -eq 202) {
  $tid = ($tk.b | ConvertFrom-Json).task_id; $st = ''
  for ($i = 0; $i -lt 10; $i++) { Start-Sleep 1; $st = ((Call GET "/api/ai/v1/analysis/tasks/$tid" $etu $null).b | ConvertFrom-Json).status; if ($st -in 'succeeded','failed') { break } }
  Check "MS6 : tache traitee par le consommateur RabbitMQ ($st)" ($st -eq 'succeeded') ''
}

Section '8. Front, monitoring, resilience (critere 11 + valeur ajoutee)'
$f = Invoke-WebRequest 'http://localhost:4300/' -UseBasicParsing; Check "front Angular (4300) -> $($f.StatusCode)" ($f.StatusCode -eq 200) ''
foreach ($u in '/api/courses','/api/quizzes','/api/forum/questions','/api/claims?studentId=etu-001','/api/leaderboard') {
  $r = Invoke-WebRequest "http://localhost:4300$u" -Headers @{Authorization="Bearer $etu"} -UseBasicParsing
  Check "front (Nginx -> Gateway) $u -> $($r.StatusCode)" ($r.StatusCode -eq 200) ''
}
$ui = Invoke-WebRequest 'http://localhost:8090/swagger-ui.html' -UseBasicParsing -MaximumRedirection 5
Check "Swagger unifie de la Gateway -> $($ui.StatusCode)" ($ui.StatusCode -eq 200) ''
foreach ($doc in 'reclamations/v3/api-docs','quiz/v3/api-docs','forum/v3/api-docs','duels/v3/api-docs','api/ai/v1/openapi.json') {
  try { $j = Invoke-RestMethod "http://localhost:8090/$doc" } catch { $j = $null }
  $bearer = $j -and (($j.components.securitySchemes | ConvertTo-Json -Depth 5) -match 'bearer')
  Check "Swagger via la Gateway /$doc : $(@($j.paths.PSObject.Properties).Count) chemins, bearer" ($j -and $bearer) ''
}
$targets = (Invoke-RestMethod 'http://localhost:9090/api/v1/targets').data.activeTargets
$bad = $targets | Where-Object { $_.health -ne 'up' } | ForEach-Object { $_.labels.job }
Check "Prometheus : $($targets.Count) cibles UP" (-not $bad) ($bad -join ', ')
docker stop unilearn-ms4-forum | Out-Null; Start-Sleep 35
Status 'MS4 arrete : la Gateway repond proprement' (Call GET '/api/forum/questions' $etu $null) @(503)
$dosDown = (Call GET "/api/claims/dossier?studentId=etu-003&courseId=2" $ens $null).b | ConvertFrom-Json
Check 'MS4 arrete : le dossier MS3 marche quand meme (forum indisponible)' ($dosDown.forum.disponible -eq $false) ''
docker start unilearn-ms4-forum | Out-Null

Write-Host "`n== RESULTAT : $script:ok OK, $script:ko KO" -ForegroundColor $(if ($script:ko) { 'Red' } else { 'Green' })
