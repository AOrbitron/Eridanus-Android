package com.eridanus.assistant.crypto

import org.junit.Assert.assertEquals
import org.junit.Test

class Sha3Test {

    @Test
    fun emptyStringMatchesFips202() {
        assertEquals(
            "a7ffc6f8bf1ed76651c14756a061d662f580ff4de43b49fa82d80a4b80f8434a",
            Sha3.sha3_256("")
        )
    }

    @Test
    fun abcMatchesFips202() {
        assertEquals(
            "3a985da74fe225b2045c172d6bd390bd855f086e3e9d525b46bfe24511431532",
            Sha3.sha3_256("abc")
        )
    }

    @Test
    fun defaultEridanusPasswordMatchesBackendHash() {
        assertEquals(
            "f6074ac37e2f8825367d9ae118a523abf16924a86414242ae921466db1e84583",
            Sha3.sha3_256("eridanus")
        )
    }

    @Test
    fun paddingBoundary135BytesMatchesPythonHashlib() {
        assertEquals(
            "8094bb53c44cfb1e67b7c30447f9a1c33696d2463ecc1d9c92538913392843c9",
            Sha3.sha3_256("a".repeat(135))
        )
    }

    @Test
    fun exactBlock136BytesMatchesPythonHashlib() {
        assertEquals(
            "3fc5559f14db8e453a0a3091edbd2bc25e11528d81c66fa570a4efdcc2695ee1",
            Sha3.sha3_256("a".repeat(136))
        )
    }

    @Test
    fun multiBlock200BytesMatchesPythonHashlib() {
        assertEquals(
            "cce34485baf2bf2aca99b94833892a4f52896d3d153f7b840cc4f9fe695f1387",
            Sha3.sha3_256("a".repeat(200))
        )
    }

    @Test
    fun utf8ChineseInputMatchesPythonHashlib() {
        assertEquals(
            "c397d49345fb9c3d34cff36077d05db3bed0798fcae2ae765a85237b4aa16b1d",
            Sha3.sha3_256("测试密码123")
        )
    }
}
