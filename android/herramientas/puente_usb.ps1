<#
  Mantiene el puente USB entre el celular y la API de la PC mientras pruebas por cable.

  Con BASE_URL = http://127.0.0.1:5000/ la app solo llega a la PC gracias a `adb reverse tcp:5000 tcp:5000`.
  Ese puente se borra al desenchufar el cable, cuando Android Studio reinicia adb o al reiniciar la PC o el
  celular, y adb no lo vuelve a crear solo. Este script lo revisa cada pocos segundos y lo rehace en cuanto
  falta; la app detecta el servidor otra vez en <= 3 s sin tocar nada (o al instante al actualizar o
  tocar el aviso).

  Uso (desde la carpeta android):   powershell -ExecutionPolicy Bypass -File herramientas\puente_usb.ps1
  Detener:                          Ctrl+C
  No hace falta con BASE_URL por WiFi (IP de la PC) ni en el emulador (10.0.2.2).
#>
param(
    [int]$Puerto = 5000,
    [int]$Segundos = 2
)

function Find-Adb {
    $candidatos = @()
    $props = Join-Path $PSScriptRoot "..\local.properties"
    if (Test-Path $props) {
        $linea = Select-String -Path $props -Pattern '^sdk\.dir=(.+)$' | Select-Object -First 1
        if ($linea) {
            $sdk = $linea.Matches[0].Groups[1].Value -replace '\\:', ':' -replace '\\\\', '\'
            $candidatos += (Join-Path $sdk "platform-tools\adb.exe")
        }
    }
    if ($env:ANDROID_HOME) { $candidatos += (Join-Path $env:ANDROID_HOME "platform-tools\adb.exe") }
    $candidatos += (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe")
    foreach ($c in $candidatos) { if (Test-Path $c) { return $c } }
    $enPath = Get-Command adb -ErrorAction SilentlyContinue
    if ($enPath) { return $enPath.Source }
    return $null
}

function Write-Estado([string]$texto, [string]$color = "Gray") {
    Write-Host ("[{0}] {1}" -f (Get-Date -Format "HH:mm:ss"), $texto) -ForegroundColor $color
}

$adb = Find-Adb
if (-not $adb) {
    Write-Host "No se encontró adb. Instala Android SDK Platform-Tools o define ANDROID_HOME." -ForegroundColor Red
    exit 1
}

$regla = "tcp:$Puerto"
$conPuente = @{}   # serial -> $true si ya tiene el puente (para avisar solo los cambios)
Write-Estado "Vigilando el puente USB $regla -> PC (cada $Segundos s). Ctrl+C para detener." "Cyan"

while ($true) {
    $lineas = & $adb devices 2>$null
    $conectados = @()
    foreach ($l in ($lineas | Select-Object -Skip 1)) {
        $partes = $l.Trim() -split '\s+'
        if ($partes.Count -ge 2 -and -not $partes[0].StartsWith("emulator-")) {
            if ($partes[1] -eq "device") { $conectados += $partes[0] }
            elseif ($partes[1] -eq "unauthorized" -and -not $conPuente.ContainsKey("aviso-$($partes[0])")) {
                Write-Estado "$($partes[0]): acepta en el celular el aviso «¿Permitir depuración USB?»" "Yellow"
                $conPuente["aviso-$($partes[0])"] = $true
            }
        }
    }

    foreach ($serial in @($conPuente.Keys | Where-Object { -not $_.StartsWith("aviso-") })) {
        if ($conectados -notcontains $serial) {
            Write-Estado "$serial desconectado: el puente se rehará al volver a conectarlo." "Yellow"
            $conPuente.Remove($serial)
        }
    }

    foreach ($serial in $conectados) {
        $lista = (& $adb -s $serial reverse --list 2>$null) -join "`n"
        if ($lista -notmatch [regex]::Escape("$regla $regla")) {
            & $adb -s $serial reverse $regla $regla 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) {
                Write-Estado "$serial conectado: puente $regla creado. La app vuelve a ver la API en <= 3 s (o al actualizar)." "Green"
                $conPuente[$serial] = $true
            } else {
                Write-Estado "$serial`: no se pudo crear el puente (se reintenta)." "Red"
            }
        } elseif (-not $conPuente.ContainsKey($serial)) {
            Write-Estado "$serial conectado: el puente $regla ya estaba activo." "Green"
            $conPuente[$serial] = $true
        }
    }

    Start-Sleep -Seconds $Segundos
}
