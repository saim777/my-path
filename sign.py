"""Signs an APK (APK Signature Scheme v2, RSA with SHA-256). The key never leaves the private folder.
usage: sign.py in.apk out.apk key.p12 file-with-password"""
import hashlib, struct, sys
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.serialization import pkcs12

src, dst, store, word = sys.argv[1:5]
key, cert, _ = pkcs12.load_key_and_certificates(open(store, 'rb').read(), open(word, 'rb').read().strip())
d = open(src, 'rb').read()
end = d.rfind(b'PK\x05\x06')
size, at = struct.unpack('<II', d[end + 12:end + 20])
assert at + size == end and d[at:at + 4] == b'PK\x01\x02', 'not a plain zip'
assert d[at - 16:at] != b'APK Sig Block 42', 'signed already'
files, directory, tail = d[:at], d[at:end], d[end:]      # the directory still begins where the signature will begin

def parts(*sections):
    out = []
    for s in sections:
        for i in range(0, len(s), 1 << 20):
            c = s[i:i + (1 << 20)]
            out.append(hashlib.sha256(b'\xa5' + struct.pack('<I', len(c)) + c).digest())
    return hashlib.sha256(b'\x5a' + struct.pack('<I', len(out)) + b''.join(out)).digest()

L = lambda b: struct.pack('<I', len(b)) + b
ALG = struct.pack('<I', 0x0103)
der = cert.public_bytes(serialization.Encoding.DER)
pub = cert.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
data = L(L(ALG + L(parts(files, directory, tail)))) + L(L(der)) + L(b'')
sig = key.sign(data, padding.PKCS1v15(), hashes.SHA256())
value = L(L(L(data) + L(L(ALG + L(sig))) + L(pub)))
pairs = struct.pack('<QI', len(value) + 4, 0x7109871A) + value
fill = -(len(pairs) + 8 + 24 + 12) % 4096                  # a full number of 4 KB pages, as Android's own tool does
pairs += struct.pack('<QI', fill + 4, 0x42726577) + b'\0' * fill
total = struct.pack('<Q', len(pairs) + 24)
block = total + pairs + total + b'APK Sig Block 42'
assert len(block) % 4096 == 0
open(dst, 'wb').write(files + block + directory + tail[:16] + struct.pack('<I', at + len(block)) + tail[20:])
print('signed', dst, len(d) + len(block), 'bytes, certificate', hashlib.sha256(der).hexdigest())
