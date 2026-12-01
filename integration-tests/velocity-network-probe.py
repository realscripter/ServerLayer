import hashlib, io, socket, struct, uuid, zlib
def vi(n):
    out = bytearray()
    while n > 127:
        out.append((n & 127) | 128)
        n >>= 7
    return bytes(out) + bytes([n])
def rv(s):
    n = 0
    for i in range(5):
        b = s.read(1)
        if not b: raise EOFError("connection closed")
        n |= (b[0] & 127) << (7*i)
        if b[0] < 128: return n
    raise ValueError("invalid varint")
def st(s):
    b = s.encode()
    return vi(len(b)) + b
channel = 'serverlayer:network_mod'
with socket.create_connection(('127.0.0.1',25591),timeout=10) as sock:
    stream = sock.makefile('rb')
    compressed = False
    def send(kind, raw=b''):
        body = vi(kind)+raw
        if compressed: body = b'\x00'+body
        sock.sendall(vi(len(body))+body)
    def read():
        length=rv(stream)
        if not 0 < length < 4_000_000: raise ValueError(length)
        frame=stream.read(length)
        buf=io.BytesIO(frame)
        if compressed and rv(buf): buf=io.BytesIO(zlib.decompress(buf.read()))
        kind=rv(buf)
        return kind,buf.read()
    send(0,vi(777)+st('127.0.0.1')+struct.pack('>H',25591)+vi(2))
    send(0,st('LayerLocalProbe')+uuid.uuid4().bytes)
    while True:
        kind,data=read()
        if kind==3: compressed=True
        elif kind==2: break
        elif kind==0: raise AssertionError(data)
    send(3)
    def config():
        while True:
            kind,data=read()
            if kind==15: send(7,b'\x00')
            elif kind==0: send(1,data+b'\x00')
            elif kind in (4,5): send(kind,data)
            elif kind==2: raise AssertionError(data)
            elif kind==3:
                send(3)
                return
    config()
    def wait_for(target):
        while True:
            kind,data=read()
            if kind==45: send(28,data)
            elif kind==62: send(45,data)
            elif kind==target: return data
    wait_for(50)
    def reply():
        while True:
            buf=io.BytesIO(wait_for(24))
            if buf.read(rv(buf)).decode()==channel: return buf.read()
    send(22,st(channel)+b'\x01')
    offer=reply()
    assert len(offer)==37 and offer[0]==1
    length=struct.unpack_from('>I',offer,1)[0]
    digest=offer[5:]
    payload=bytearray()
    import time
    while len(payload)<length:
        time.sleep(0.06)
        send(22,st(channel)+b'\x02'+struct.pack('>I',len(payload))+digest)
        chunk=reply()
        assert chunk[:37]==b'\x02'+struct.pack('>I',len(payload))+digest
        payload+=chunk[37:]
    assert len(payload)==length and hashlib.sha256(payload).digest()==digest
    print('PASS: real Velocity delivered the entire verified fixture through the play channel')
    send(7,st('server beta'))
    wait_for(120)
    send(16)
    config()
    wait_for(50)
    print('PASS: the same connection entered beta through Velocity')
