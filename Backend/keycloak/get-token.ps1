# Obtenir un jeton Keycloak (realm unilearn) et le copier dans le presse-papiers.
#   .\get-token.ps1                       -> etu-001 / password (STUDENT)
#   .\get-token.ps1 prof-001 password     -> TEACHER
#   .\get-token.ps1 admin admin           -> ADMIN
param(
    [string]$Username = "etu-001",
    [string]$Password = "password",
    [string]$KeycloakUrl = "http://localhost:8180"
)

$response = Invoke-RestMethod -Method Post `
    -Uri "$KeycloakUrl/realms/unilearn/protocol/openid-connect/token" `
    -ContentType "application/x-www-form-urlencoded" `
    -Body @{ grant_type = "password"; client_id = "unilearn-client"; username = $Username; password = $Password }

$token = $response.access_token
Set-Clipboard -Value $token

# Afficher le contenu du jeton (partie centrale, encodee en base64url) : iss, preferred_username, roles
$payload = $token.Split(".")[1].Replace("-", "+").Replace("_", "/")
switch ($payload.Length % 4) { 2 { $payload += "==" } 3 { $payload += "=" } }
$claims = [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($payload)) | ConvertFrom-Json

Write-Host "Jeton de $($claims.preferred_username) copie dans le presse-papiers (valable $($response.expires_in) s)"
Write-Host "iss   : $($claims.iss)"
Write-Host "roles : $($claims.realm_access.roles -join ', ')"
Write-Host ""
Write-Host "Exemple : curl.exe -H `"Authorization: Bearer <colle ici>`" http://localhost:8080/api/quizzes"
