# Takes an in-game screenshot (F2) and copies it to the given path. Used because desktop capture shows the game window blank on this display.
param([string]$out)
Add-Type @"
using System;using System.Runtime.InteropServices;
public class GS{[DllImport("user32.dll")]public static extern void keybd_event(byte k,byte s,int f,int e);[DllImport("user32.dll")]public static extern bool SetForegroundWindow(IntPtr h);[DllImport("user32.dll")]public static extern IntPtr GetForegroundWindow();}
"@
$dir = "$env:APPDATA\ModrinthApp\profiles\SCP Dev 1.20.1\screenshots"
$before = (Get-ChildItem $dir | sort LastWriteTime -desc | select -First 1).Name
$p = Get-Process javaw | ? {$_.MainWindowTitle -like 'Minecraft*'} | select -First 1
[GS]::SetForegroundWindow($p.MainWindowHandle) | out-null;
# safety: never send keys unless Minecraft really is the front window (otherwise they would land in another app)
if (-not $p -or [GS]::GetForegroundWindow() -ne $p.MainWindowHandle) { Start-Sleep -Milliseconds 400; [GS]::SetForegroundWindow($p.MainWindowHandle) | out-null; Start-Sleep -Milliseconds 300 }
if (-not $p -or [GS]::GetForegroundWindow() -ne $p.MainWindowHandle) { "ABORT: Minecraft is not the front window, no keys sent"; exit 3 }
 Start-Sleep -Milliseconds 400
[GS]::keybd_event(0x71,0x3C,0,0); Start-Sleep -Milliseconds 120; [GS]::keybd_event(0x71,0x3C,2,0)
for ($i = 0; $i -lt 20; $i++) { Start-Sleep -Milliseconds 300; $n = (Get-ChildItem $dir | sort LastWriteTime -desc | select -First 1).Name; if ($n -ne $before) { break } }
Start-Sleep -Milliseconds 400
Copy-Item "$dir\$n" $out -Force; "saved $out"
