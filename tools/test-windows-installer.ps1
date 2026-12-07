# Installs the installer that tools\package-windows.ps1 made in target\dist silently for this user, runs the installed
# app's commands, checks its licences and Start menu shortcut, uninstalls it and checks that nothing is left. For CI and
# the release, on a Windows runner; on your own computer it would replace an installed copy.
# Usage: powershell -ExecutionPolicy Bypass -File tools\test-windows-installer.ps1
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

$setup = Get-ChildItem target\dist\car-charge-planner-*.exe
$upgradeCode = "{93C62923-67A1-4866-AF93-AC179A22A9F0}"  # --win-upgrade-uuid in tools\package-windows.ps1
$app = "$env:LOCALAPPDATA\Programs\car-charge-planner\car-charge-planner.exe"
$menu = "$env:APPDATA\Microsoft\Windows\Start Menu\Programs"
$msi = New-Object -ComObject WindowsInstaller.Installer

# jpackage's exe hands its arguments to the MSI inside it
$step = Start-Process $setup.FullName -ArgumentList "/quiet", "/norestart" -Wait -PassThru
if ($step.ExitCode -ne 0) { throw "install: exit code $($step.ExitCode)" }
if (-not (Test-Path $app)) { throw "nothing installed at $app" }
if (-not (Test-Path (Join-Path (Split-Path $app) "legal\LICENSE"))) { throw "no legal\LICENSE beside $app" }
if (-not (Get-ChildItem $menu -Recurse -Filter car-charge-planner.lnk)) { throw "no Start menu shortcut" }

# "quit" with no copy running starts the runtime and the app, finds nothing to quit and exits with 0; an unknown
# command exits with 2, which shows the exit code really comes from the app
$run = Start-Process $app -ArgumentList "quit" -Wait -PassThru
if ($run.ExitCode -ne 0) { throw "installed app, quit: exit code $($run.ExitCode)" }
$run = Start-Process $app -ArgumentList "no-such-command" -Wait -PassThru
if ($run.ExitCode -ne 2) { throw "installed app, unknown command: exit code $($run.ExitCode), expected 2" }

$products = @($msi.RelatedProducts($upgradeCode))
if ($products.Count -ne 1) { throw "expected one installed product, found $($products.Count)" }
$step = Start-Process msiexec.exe -ArgumentList "/x", $products[0], "/quiet", "/norestart" -Wait -PassThru
if ($step.ExitCode -ne 0) { throw "uninstall: exit code $($step.ExitCode)" }
if ((Test-Path $app) -or (Get-ChildItem $menu -Recurse -Filter car-charge-planner.lnk) -or
    @($msi.RelatedProducts($upgradeCode)).Count) {
  throw "the uninstaller left something behind"
}
"installed, started and removed cleanly"
