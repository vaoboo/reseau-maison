<#
Installe l'agent comme service Windows avec NSSM.
À lancer dans un PowerShell administrateur (ne rien installer sans l'avoir relu).

Exemple :
  .\install_service.ps1 -AgentDir D:\Outils\Dev\Projet_Monitor\reseau-maison\agent `
      -Nssm C:\Tools\nssm\nssm.exe
#>
param(
    [Parameter(Mandatory = $true)][string]$AgentDir,
    [string]$Nssm = "nssm.exe",
    [string]$ServiceName = "ReseauAgent",
    [string]$Python = "",
    [string]$ConfigPath = "",
    [string]$LogDir = ""
)

$ErrorActionPreference = "Stop"

$principal = [Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    throw "Ce script doit être exécuté en administrateur."
}

if (-not $Python) { $Python = Join-Path $AgentDir ".venv\Scripts\python.exe" }
if (-not $ConfigPath) { $ConfigPath = Join-Path $AgentDir "config.toml" }
if (-not $LogDir) { $LogDir = Join-Path $AgentDir "logs" }

foreach ($p in @($Python, $ConfigPath)) {
    if (-not (Test-Path $p)) { throw "Introuvable : $p" }
}
New-Item -ItemType Directory -Force $LogDir | Out-Null

& $Nssm install $ServiceName $Python
& $Nssm set $ServiceName AppDirectory $AgentDir
& $Nssm set $ServiceName AppParameters "-m reseau_agent.main --config `"$ConfigPath`""
& $Nssm set $ServiceName AppStdout (Join-Path $LogDir "agent.out.log")
& $Nssm set $ServiceName AppStderr (Join-Path $LogDir "agent.err.log")
& $Nssm set $ServiceName AppRotateFiles 1
& $Nssm set $ServiceName AppRotateOnline 1
& $Nssm set $ServiceName AppRotateBytes 5242880
& $Nssm set $ServiceName Start SERVICE_AUTO_START

Write-Host "Service $ServiceName installé. Démarrer avec : nssm start $ServiceName"
