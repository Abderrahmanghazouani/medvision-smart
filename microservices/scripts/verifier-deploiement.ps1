# Final Verification du pipeline : chaque service doit être « passing » dans Consul,
# puis la Gateway et le front doivent répondre. Échoue (exit 1) après le délai.
$services = 'auth-service','api-gateway','exam-image-service','segmentation-service','mask-review-service','ai-inference'
$limite = (Get-Date).AddMinutes(5)

foreach ($s in $services) {
    $ok = $false
    while (-not $ok -and (Get-Date) -lt $limite) {
        try {
            $instances = Invoke-RestMethod "http://localhost:8500/v1/health/service/$($s)?passing=true" -TimeoutSec 5
            $ok = @($instances).Count -gt 0
        } catch {
            Write-Verbose "$s pas encore joignable : $($_.Exception.Message)"
        }
        if (-not $ok) { Start-Sleep -Seconds 5 }
    }
    if ($ok) { Write-Host "[OK]    $s : passing dans Consul" }
    else     { Write-Host "[ECHEC] $s : pas sain dans Consul après 5 min"; exit 1 }
}

foreach ($url in 'http://localhost:8080/actuator/health','http://localhost:4300/') {
    try {
        $r = Invoke-WebRequest $url -UseBasicParsing -TimeoutSec 10
        Write-Host "[OK]    $url : HTTP $($r.StatusCode)"
    } catch {
        Write-Host "[ECHEC] $url : $($_.Exception.Message)"; exit 1
    }
}
Write-Host 'Déploiement vérifié : tous les services répondent.'
