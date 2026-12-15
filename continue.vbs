Set shell = CreateObject("WScript.Shell")

scriptPath = CreateObject("Scripting.FileSystemObject").BuildPath( _
    CreateObject("Scripting.FileSystemObject").GetParentFolderName(WScript.ScriptFullName), _
    "continue.ps1" _
)

shell.Run "powershell.exe -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File """ & scriptPath & """", 0, False
