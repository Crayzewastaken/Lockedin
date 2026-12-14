package com.lockedin.morning.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class Ed25519Test {
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    private fun b64(s: String) = Base64.getDecoder().decode(s)

    @Test fun rfc8032Vector1() {
        val pub = hex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val sig = hex("e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b")
        assertTrue(Ed25519.verify(pub, ByteArray(0), sig))
        assertFalse(Ed25519.verify(pub, byteArrayOf(1), sig))
    }

    @Test fun nodeSignatureWithAppKey() {
        val pub = b64("Whb5TwpM7ZZi23Vmqd46rAJarTiu+sDCxStwacq1dnM=")
        val msg = b64("eyJwcm9kdWN0IjoibG9ja2VkaW4tcHJvIiwidGVzdCI6MX0=")
        val sig = b64("N1Ja4mjGjNbMorWQeMAu49mmdueBG9bjqjypLEfylxbbB1jfRNv3YzDciQ4TeBnddP866K3JZ9Xb/EsepLg7AQ==")
        assertTrue(Ed25519.verify(pub, msg, sig))
        val bad = sig.copyOf().also { it[5] = (it[5] + 1).toByte() }
        assertFalse(Ed25519.verify(pub, msg, bad))
        assertFalse(Ed25519.verify(pub, msg + 1, sig))
    }
}
