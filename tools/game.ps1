# usage: game.ps1 restart | cmd "<chat command>" <waitSecs> | shot <path>
param([string]$mode,[string]$arg1="",[int]$arg2=8)
Add-Type @"
using System;using System.Runtime.InteropServices;
public class G{[DllImport("user32.dll")]public static extern bool SetCursorPos(int x,int y);[DllImport("user32.dll")]public static extern void mouse_event(int f,int x,int y,int d,int e);[DllImport("user32.dll")]public static extern bool SetForegroundWindow(IntPtr h);[DllImport("user32.dll")]public static extern bool ShowWindow(IntPtr h,int c);[DllImport("user32.dll")]public static extern bool SetWindowPos(IntPtr h,IntPtr a,int x,int y,int cx,int cy,uint f);}
"@
Add-Type -AssemblyName System.Windows.Forms
function Click($x,$y){[G]::SetCursorPos($x,$y);Start-Sleep -Milliseconds 250;[G]::mouse_event(2,0,0,0,0);[G]::mouse_event(4,0,0,0,0)}
function Mc{Get-Process javaw -ErrorAction SilentlyContinue | ? {$_.MainWindowTitle -like 'Minecraft*'} | select -First 1}
function Front($p){[G]::ShowWindow($p.MainWindowHandle,3)|out-null;[G]::SetWindowPos($p.MainWindowHandle,[IntPtr](-1),0,0,0,0,0x43)|out-null;[G]::SetForegroundWindow($p.MainWindowHandle)|out-null;Start-Sleep 1}
function Shot($path){& ffmpeg -y -v error -f gdigrab -framerate 1 -i desktop -frames:v 1 $path}
if($mode -eq 'restart'){
  Get-Process javaw -ErrorAction SilentlyContinue | Stop-Process -Force; Start-Sleep 3
  $m=Get-Process | ? {$_.MainWindowTitle -like 'SCP Dev*' -or $_.Name -like 'Modrinth*'} | ? {$_.MainWindowHandle -ne 0} | select -First 1
  [G]::ShowWindow($m.MainWindowHandle,3)|out-null;[G]::SetForegroundWindow($m.MainWindowHandle)|out-null;Start-Sleep 2
  Click 1436 95
  for($i=0;$i -lt 40;$i++){Start-Sleep 3; if(Mc){break}}
  Start-Sleep 45; $p=Mc; Front $p
  Click 960 390; Start-Sleep 2; Click 844 145; Start-Sleep 1
  [System.Windows.Forms.SendKeys]::SendWait("{ENTER}"); Start-Sleep 25
}
if($mode -eq 'cmd'){
  $p=Mc; Front $p
  [System.Windows.Forms.SendKeys]::SendWait("t"); Start-Sleep -Milliseconds 700
  [System.Windows.Forms.SendKeys]::SendWait(([regex]::Replace($arg1,'[\{\}\^\+%~\(\)]',{param($m) '{'+$m.Value+'}'}))+"{ENTER}"); Start-Sleep $arg2
}
if($mode -eq 'shot'){ $p=Mc; Front $p; Shot $arg1 }
"done $mode"
