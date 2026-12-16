from Crypto.Cipher import PKCS1_v1_5
from Crypto.PublicKey import RSA

from reseau_agent.collectors.deco import aes_decrypt, aes_encrypt, rsa_encrypt, security_encode

ALPHABET = "abcdefghij"
KEY = RSA.generate(1024)

def test_security_encode_xors_chars_into_the_alphabet():
    assert security_encode("ab", "cd", ALPHABET) == "cg"

def test_security_encode_pads_the_shorter_side_with_187():
    assert security_encode("a", "ab", ALPHABET) == "ah"

def test_rsa_encrypt_roundtrips_through_pkcs1_v1_5():
    encrypted = bytes.fromhex(rsa_encrypt(KEY.n, KEY.e, b"secret"))
    assert PKCS1_v1_5.new(KEY).decrypt(encrypted, b"") == b"secret"

def test_rsa_encrypt_splits_a_long_plaintext_in_blocks():
    encrypted = bytes.fromhex(rsa_encrypt(KEY.n, KEY.e, b"x" * 200))
    assert len(encrypted) == 2 * ((KEY.n.bit_length() + 7) // 8)

def test_aes_roundtrip_with_pkcs7_padding():
    key, iv = b"1234567890123456", b"6543210987654321"
    ciphertext = aes_encrypt(key, iv, b'{"a":1}')
    assert len(ciphertext) % 16 == 0
    assert aes_decrypt(key, iv, ciphertext) == b'{"a":1}'
