"""Local WebRTC data-channel test. Synthetic events, no external signaling service."""
import asyncio
import base64
import json
import os
import subprocess
from unittest.mock import patch
from aiortc import RTCConfiguration, RTCPeerConnection
from quickjs_probe import replay

async def one(case):
    config = RTCConfiguration(iceServers=[])
    a, b = RTCPeerConnection(config), RTCPeerConnection(config)
    try:
        client, server = [p.createDataChannel("", negotiated=True, id=0) for p in (a,b)]
        ready = asyncio.Event()
        inbox = asyncio.Queue()
        server.on("open",ready.set)
        client.on("message",inbox.put_nowait)
        await a.setLocalDescription(await a.createOffer())
        await b.setRemoteDescription(a.localDescription)
        await b.setLocalDescription(await b.createAnswer())
        await a.setRemoteDescription(b.localDescription)
        if server.readyState != "open":
            await ready.wait()
        assert client.readyState=="open" or client.readyState=="connecting"
        packets = []
        for n in range(100):
            event = json.dumps({"type":"telemetry.frame","sequence":n})
            packets.append(event if n%2==0 else event.encode())
        created = json.dumps({"type":"session.created","session":{"id":"fixture"}})
        if case=="text": packets.append(created)
        if case=="binary": packets.append(created.encode())
        if case=="rejected": packets.append(b'{"type":"error","error":{"code":"access_denied"}}')
        # One text message immediately after opening, with no telemetry.
        # The old device report did not include a field, so exercise both
        # a known optional field and a value outside the diagnostic allowlist.
        if case in ("schema", "unlisted", "platform"):
            field = {"schema": "drawing", "unlisted": "private-fixture", "platform": "platform"}[case]
            packets = [json.dumps({"type": "error", "error": {
                "code": "invalid_value", "param": "session.computer." + field, "message": "private-fixture"
            }})]
        if case=="mismatch": packets.append(b'{"type":"session.created","session":{"id":"other"}}')
        if case=="invalid": packets.append(b'{\xff}')
        for item in packets:
            server.send(item)
        incoming = [await inbox.get() for item in packets]
        assert incoming == packets
        data = b"".join(base64.b64encode(x if isinstance(x,bytes) else x.encode())+b"\n" for x in incoming)
        frames = subprocess.run(["java","-cp",os.environ['PROBE_CP'],"ChannelProbe"],
            input=data,check=True,capture_output=True).stdout.splitlines()
        assert len(frames)==len(packets)
        assert all(f!=b'-' for f in frames[:-1])
        assert (frames[-1]==b'-') == (case=="invalid")
        contents = [base64.b64decode(f).decode() for f in frames if f!=b'-']
        replay(case, contents)
        subprocess.run(["node","cinema/tools/joyride-check/transport.mjs",case],
            input=json.dumps(contents).encode(),check=True)
    finally:
        await a.close()
        await b.close()

async def main():
    for case in ("text","binary","rejected","mismatch","invalid","schema","unlisted","platform"):
        await asyncio.wait_for(one(case),timeout=60)

if __name__ == "__main__":
    # aioice skips the loopback adapter during automatic discovery. Only
    # discover localhost for this fixture. ICE, DTLS and SCTP run normally.
    with patch("aioice.ice.get_host_addresses", return_value=["127.0.0.1"]):
        asyncio.run(main())
