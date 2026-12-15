Add-Type -AssemblyName System.Windows.Forms

Start-Sleep -Seconds 1
[System.Windows.Forms.SendKeys]::SendWait("Please continue where you left off.")
[System.Windows.Forms.SendKeys]::SendWait("{ENTER}")
