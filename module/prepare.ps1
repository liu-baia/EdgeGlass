#Requires -Version 7.0
$ErrorActionPreference='Stop'
$version='102.0.0'
$base='https://repo.maven.apache.org/maven2/io/github/libxposed'
$dependencies=@(
    @{
        Artifact='api'
        Target='lib/classes.jar'
        ArchiveHash='423484A6E1807E7A423C4B88FCD8176D104318259D91791877FED88FE91479D0'
        JarHash='A515DD7A53CD7A47C05E101DFF77D61ACB3091A97B20A885B9EA3494412DB985'
    }
    @{
        Artifact='service'
        Target='lib/service/classes.jar'
        ArchiveHash='A665E4AF4638924047F5D5CB610553E15BC2C0EA2CE64A27AFB6DEE257FF014C'
        JarHash='B07BC86B9DA1E9ADC4FD967D5F27A37F1907E8234594A20E6928C78981F0F37F'
    }
    @{
        Artifact='interface'
        Target='lib/interface/classes.jar'
        ArchiveHash='4E0B76D6050BE1D3DC0D35525180AD7D9B60A47FD8D8FE1D18C2BDC840BE9DDB'
        JarHash='08711ECEB0FFB64CBADE3536FA7BB48A5FE3420DFDB1E3EDDE12CEA006AE207F'
    }
)

$client=[Net.Http.HttpClient]::new()
try {
    foreach ($dependency in $dependencies) {
        $name=$dependency.Artifact
        $target=Join-Path $PSScriptRoot $dependency.Target
        if (Test-Path -LiteralPath $target) {
            if ((Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash -ne $dependency.JarHash) {
                throw "Unexpected file at $target. Move it aside before running this script again."
            }
            Write-Host "Verified libxposed $name $version"
            continue
        }
        $uri="$base/$name/$version/$name-$version.aar"
        $data=$client.GetByteArrayAsync($uri).GetAwaiter().GetResult()
        $buffer=[IO.MemoryStream]::new($data)
        $jar=[IO.MemoryStream]::new()
        try {
            if ((Get-FileHash -InputStream $buffer -Algorithm SHA256).Hash -ne $dependency.ArchiveHash) {
                throw "Archive checksum mismatch for $name"
            }
            $buffer.Position=0
            $archive=[IO.Compression.ZipArchive]::new($buffer,[IO.Compression.ZipArchiveMode]::Read)
            try {
                $stream=$archive.GetEntry('classes.jar').Open()
                try { $stream.CopyTo($jar) } finally { $stream.Dispose() }
            } finally { $archive.Dispose() }
            $jar.Position=0
            if ((Get-FileHash -InputStream $jar -Algorithm SHA256).Hash -ne $dependency.JarHash) {
                throw "JAR checksum mismatch for $name"
            }
            [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($target)) | Out-Null
            $file=[IO.File]::Open($target,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write)
            try { $jar.WriteTo($file) } finally { $file.Dispose() }
            Write-Host "Installed libxposed $name $version"
        } finally {
            $buffer.Dispose()
            $jar.Dispose()
        }
    }
} finally { $client.Dispose() }
