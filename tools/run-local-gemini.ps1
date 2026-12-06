$secureKey = Read-Host "Nhập Gemini API key (chỉ giữ trong process này)" -AsSecureString
$keyPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureKey)
$hadPreviousKey = Test-Path Env:GEMINI_API_KEY
$previousKey = $env:GEMINI_API_KEY
try {
    $env:GEMINI_API_KEY = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($keyPointer)
    python (Join-Path $PSScriptRoot 'local_gemini_server.py')
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($keyPointer)
    if ($hadPreviousKey) {
        $env:GEMINI_API_KEY = $previousKey
    } else {
        Remove-Item Env:GEMINI_API_KEY -ErrorAction SilentlyContinue
    }
    $secureKey.Dispose()
}
