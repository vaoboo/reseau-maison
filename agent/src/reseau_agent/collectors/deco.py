"""VAO-61 : API locale du mesh TP-Link Deco, en lecture seule."""
from __future__ import annotations

from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.PublicKey import RSA
from Crypto.Util.Padding import pad, unpad


def security_encode(left: str, right: str, alphabet: str) -> str:
    """Le défi du Deco : XOR caractère à caractère, replié sur son alphabet (187 au-delà)."""
    encoded = []
    for index in range(max(len(left), len(right))):
        left_code = ord(left[index]) if index < len(left) else 187
        right_code = ord(right[index]) if index < len(right) else 187
        encoded.append(alphabet[(left_code ^ right_code) % len(alphabet)])
    return "".join(encoded)


def rsa_encrypt(n: int, e: int, plaintext: bytes) -> str:
    """PKCS#1 v1.5 par blocs (taille du module - 11 octets), hexadécimal concaténé."""
    encryptor = PKCS1_v1_5.new(RSA.construct((n, e)))
    block_size = (n.bit_length() + 7) // 8
    per_block = block_size - 11
    return "".join(
        encryptor.encrypt(plaintext[i:i + per_block]).hex()
        for i in range(0, len(plaintext), per_block)
    )


def aes_encrypt(key: bytes, iv: bytes, plaintext: bytes) -> bytes:
    return AES.new(key, AES.MODE_CBC, iv).encrypt(pad(plaintext, AES.block_size))


def aes_decrypt(key: bytes, iv: bytes, ciphertext: bytes) -> bytes:
    return unpad(AES.new(key, AES.MODE_CBC, iv).decrypt(ciphertext), AES.block_size)
