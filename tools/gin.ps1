# Sends input to the Minecraft window. usage: gin.ps1 click X Y | key NAME | type "text" | hold NAME SECONDS | cmd "/command"
param([string]$mode, [string]$a = "", [string]$b = "")
Add-Type @"
using System;using System.Runtime.InteropServices;
public class GIn{[DllImport("user32.dll")]public static extern bool SetCursorPos(int x,int y);[DllImport("user32.dll")]public static extern void mouse_event(int f,int x,int y,int d,int e);[DllImport("user32.dll")]public static extern void keybd_event(byte k,byte s,int f,int e);[DllImport("user32.dll")]public static extern bool SetForegroundWindow(IntPtr h);[DllImport("user32.dll")]public static extern IntPtr GetForegroundWindow();}
"@
Add-Type -AssemblyName System.Windows.Forms
$p = Get-Process javaw | ? {$_.MainWindowTitle -like 'Minecraft*'} | select -First 1
[GIn]::SetForegroundWindow($p.MainWindowHandle) | out-null;
# safety: never send keys unless Minecraft really is the front window (otherwise they would land in another app)
if (-not $p -or [GIn]::GetForegroundWindow() -ne $p.MainWindowHandle) { Start-Sleep -Milliseconds 400; [GIn]::SetForegroundWindow($p.MainWindowHandle) | out-null; Start-Sleep -Milliseconds 300 }
if (-not $p -or [GIn]::GetForegroundWindow() -ne $p.MainWindowHandle) { "ABORT: Minecraft is not the front window, no keys sent"; exit 3 }
 Start-Sleep -Milliseconds 300
$vk = @{ esc = 0x1B; enter = 0x0D; t = 0x54; c = 0x43; w = 0x57; one = 0x31; two = 0x32; three = 0x33; f1 = 0x70; shift = 0x10; space = 0x20; tab = 0x09; down = 0x28; up = 0x26; f3 = 0x72 }
switch ($mode) {
  "click" { [GIn]::SetCursorPos([int]$a, [int]$b); Start-Sleep -Milliseconds 250; [GIn]::mouse_event(2,0,0,0,0); Start-Sleep -Milliseconds 80; [GIn]::mouse_event(4,0,0,0,0) }
  "key"   { $k = [byte]$vk[$a]; [GIn]::keybd_event($k,0,0,0); Start-Sleep -Milliseconds 100; [GIn]::keybd_event($k,0,2,0) }
  "f3p"   { [GIn]::keybd_event(0x72,0,0,0); Start-Sleep -Milliseconds 100; [GIn]::keybd_event(0x50,0,0,0); Start-Sleep -Milliseconds 80; [GIn]::keybd_event(0x50,0,2,0); [GIn]::keybd_event(0x72,0,2,0) }
  "altf4" { [GIn]::keybd_event(0x12,0,0,0); Start-Sleep -Milliseconds 60; [GIn]::keybd_event(0x73,0,0,0); Start-Sleep -Milliseconds 80; [GIn]::keybd_event(0x73,0,2,0); [GIn]::keybd_event(0x12,0,2,0) }
  "hold"  { $k = [byte]$vk[$a]; [GIn]::keybd_event($k,0,0,0); Start-Sleep -Milliseconds ([int]([double]$b * 1000)); [GIn]::keybd_event($k,0,2,0) }
  "type"  { [System.Windows.Forms.SendKeys]::SendWait(([regex]::Replace($a,'[\{\}\^\+%~\(\)]',{param($m) '{'+$m.Value+'}'}))) }
  "cmd"   { [GIn]::keybd_event(0x54,0,0,0); Start-Sleep -Milliseconds 80; [GIn]::keybd_event(0x54,0,2,0); Start-Sleep -Milliseconds 700
            [System.Windows.Forms.SendKeys]::SendWait(([regex]::Replace($a,'[\{\}\^\+%~\(\)]',{param($m) '{'+$m.Value+'}'})) + "{ENTER}") }
}
"ok $mode"
