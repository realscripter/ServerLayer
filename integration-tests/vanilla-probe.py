"""Check that a vanilla login attempt gets ServerLayer's disconnect on localhost Paper 26.2."""
from socket import create_connection
from uuid import uuid4

def varint(value):
    result = bytearray()
    while value > 127:
        result.append((value & 127) | 128)
        value >>= 7
    result.append(value)
    return bytes(result)

def string(value):
    data = value.encode("utf-8")
    return varint(len(data)) + data

def packet(kind, payload=b""):
    body = varint(kind) + payload
    return varint(len(body)) + body

def read_varint(stream):
    result = 0
    for index in range(5):
        char = stream.read(1)
        if not char:
            raise EOFError
        result |= (char[0] & 127) << (7 * index)
        if not char[0] & 128:
            return result
    raise ValueError("Invalid packet length")

with create_connection(("127.0.0.1", 25588), timeout=15) as sock, sock.makefile("rb") as stream:
    sock.sendall(packet(0, varint(776) + string("localhost") + (25588).to_bytes(2, "big") + varint(2)))
    sock.sendall(packet(0, string("VanillaProbe") + uuid4().bytes))
    while True:
        size = read_varint(stream)
        assert 0 < size <= 4_000_000, size
        data = stream.read(size)
        if data[0] == 2:
            break
    sock.sendall(packet(3))
    while True:
        size = read_varint(stream)
        assert 0 < size <= 4_000_000, size
        data = stream.read(size)
        if data[0] == 14:  # Select Known Packs
            sock.sendall(packet(7, varint(0)))
        if data[0] == 0:  # Cookie request, answer without a stored value
            sock.sendall(packet(1, data[1:] + bytes([0])))
        if data[0] == 3:
            raise AssertionError("Server reached play without ServerLayer")
        if data[0] == 2 and b"ServerLayer is required to join this server" in data:
            print("PASS: vanilla client received the ServerLayer installation message during configuration")
            break
