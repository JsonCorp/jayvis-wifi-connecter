# VPN 등으로 멀티캐스트 라우트가 다른 인터페이스로 잡혀 adb 내장 mDNS(Openscreen)가 실패할 때,
# 각 로컬 IPv4 인터페이스에서 직접 mDNS(RFC 6762 legacy unicast) 질의를 보내 무선 디버깅 서비스를 찾는다.
# 반환: [pscustomobject]@{ Name; Ip; Port; Via }

function Read-DnsName([byte[]]$buf, [ref]$pos) {
    $labels = @(); $p = $pos.Value; $jumped = $false; $guard = 0
    while ($guard++ -lt 64) {
        $len = $buf[$p]
        if ($len -eq 0) { $p++; break }
        if (($len -band 0xC0) -eq 0xC0) {
            $ptr = (($len -band 0x3F) -shl 8) -bor $buf[$p + 1]
            if (-not $jumped) { $pos.Value = $p + 2 }
            $jumped = $true; $p = $ptr; continue
        }
        $labels += [Text.Encoding]::UTF8.GetString($buf, $p + 1, $len)
        $p += 1 + $len
    }
    if (-not $jumped) { $pos.Value = $p }
    return ($labels -join '.')
}

function Read-U16([byte[]]$b, [int]$i) { return ([int]$b[$i] -shl 8) -bor $b[$i + 1] }

function New-MdnsQuery([string]$name) {
    $ms = New-Object IO.MemoryStream
    $hdr = [byte[]](0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0)   # id=0, flags=0, qdcount=1
    $ms.Write($hdr, 0, $hdr.Length)
    foreach ($label in $name.Split('.')) {
        $lb = [Text.Encoding]::UTF8.GetBytes($label)
        $ms.WriteByte($lb.Length); $ms.Write($lb, 0, $lb.Length)
    }
    $tail = [byte[]](0, 0, 12, 0, 1)                      # root, QTYPE=PTR, QCLASS=IN
    $ms.Write($tail, 0, $tail.Length)
    return $ms.ToArray()
}

function Parse-MdnsResponse([byte[]]$buf) {
    $res = @{ ptr = @(); srv = @{}; a = @{} }
    $qd = Read-U16 $buf 4
    $total = (Read-U16 $buf 6) + (Read-U16 $buf 8) + (Read-U16 $buf 10)
    $pos = 12
    for ($i = 0; $i -lt $qd; $i++) { [void](Read-DnsName $buf ([ref]$pos)); $pos += 4 }
    for ($i = 0; $i -lt $total; $i++) {
        $name = Read-DnsName $buf ([ref]$pos)
        $type = Read-U16 $buf $pos; $rdlen = Read-U16 $buf ($pos + 8); $rd = $pos + 10
        switch ($type) {
            12 { $p = $rd; $res.ptr += (Read-DnsName $buf ([ref]$p)) }
            33 { $p = $rd + 6; $res.srv[$name] = @{ port = (Read-U16 $buf ($rd + 4)); target = (Read-DnsName $buf ([ref]$p)) } }
            1  { if ($rdlen -eq 4) { $res.a[$name] = "{0}.{1}.{2}.{3}" -f $buf[$rd], $buf[$rd + 1], $buf[$rd + 2], $buf[$rd + 3] } }
        }
        $pos = $rd + $rdlen
    }
    return $res
}

function Find-AdbTlsMdns {
    [CmdletBinding()]
    param([string]$Service = '_adb-tls-connect._tcp.local', [int]$TimeoutMs = 2500)

    $query = New-MdnsQuery $Service
    $localIps = [Net.NetworkInformation.NetworkInterface]::GetAllNetworkInterfaces() |
        Where-Object { $_.OperationalStatus -eq 'Up' -and $_.NetworkInterfaceType -ne 'Loopback' } |
        ForEach-Object { $_.GetIPProperties().UnicastAddresses } |
        Where-Object { $_.Address.AddressFamily -eq 'InterNetwork' -and -not $_.Address.ToString().StartsWith('169.254.') } |
        ForEach-Object { $_.Address }

    $socks = @()
    foreach ($ip in $localIps) {
        try {
            # 임의 포트(≠5353)에서 질의 → 응답자가 질의자에게 유니캐스트로 직접 응답(legacy unicast)
            $s = New-Object Net.Sockets.Socket([Net.Sockets.AddressFamily]::InterNetwork, [Net.Sockets.SocketType]::Dgram, [Net.Sockets.ProtocolType]::Udp)
            $s.Bind((New-Object Net.IPEndPoint($ip, 0)))
            $s.SetSocketOption([Net.Sockets.SocketOptionLevel]::IP, [Net.Sockets.SocketOptionName]::MulticastInterface, $ip.GetAddressBytes())
            $s.SetSocketOption([Net.Sockets.SocketOptionLevel]::IP, [Net.Sockets.SocketOptionName]::MulticastTimeToLive, 255)
            [void]$s.SendTo($query, (New-Object Net.IPEndPoint([Net.IPAddress]::Parse('224.0.0.251'), 5353)))
            $socks += [pscustomobject]@{ Sock = $s; Ip = $ip.ToString() }
            Write-Verbose "query sent via $ip"
        } catch { Write-Verbose "skip $ip : $($_.Exception.Message)" }
    }

    $found = @{}
    $deadline = [DateTime]::UtcNow.AddMilliseconds($TimeoutMs)
    $buf = New-Object byte[] 9000
    while ([DateTime]::UtcNow -lt $deadline -and $socks.Count -gt 0) {
        foreach ($e in $socks) {
            while ($e.Sock.Available -gt 0) {
                $remote = [Net.EndPoint](New-Object Net.IPEndPoint([Net.IPAddress]::Any, 0))
                $n = $e.Sock.ReceiveFrom($buf, [ref]$remote)
                try { $r = Parse-MdnsResponse ($buf[0..($n - 1)]) } catch { continue }
                foreach ($inst in $r.srv.Keys) {
                    if (-not $inst.EndsWith($Service)) { continue }
                    $srv = $r.srv[$inst]
                    $addr = if ($r.a.ContainsKey($srv.target)) { $r.a[$srv.target] } else { $remote.Address.ToString() }
                    $key = "$addr`:$($srv.port)"
                    if (-not $found.ContainsKey($key)) {
                        $found[$key] = [pscustomobject]@{ Name = $inst.Replace(".$Service", ''); Ip = $addr; Port = $srv.port; Via = $e.Ip }
                    }
                }
            }
        }
        Start-Sleep -Milliseconds 50
    }
    $socks | ForEach-Object { $_.Sock.Close() }
    return $found.Values
}
