package com.holynsmp.app

import android.util.Base64
import java.util.Locale

/**
 * Permission-dialog strings, stored xor-encrypted so the dex never
 * contains the plaintext (repackaging can't simply swap the copy) and
 * static extraction yields ciphertext only. Decrypted at display time.
 */
object PermText {

    private const val KEY = 0x5A

    private const val TITLE_ZH = "s8basvzbv/fCv9jyvMfZs8PK"
    private const val TITLE_EN = "CS41KDs9P3oqPyg3MykpMzU0eig/Ky8zKD8+"
    private const val MSG_ZH = "EjU2IzQJFwp6s8basvzbudrWvNPavMbTvMzdvuHssvTls830udrXvMfZs8PKvuH/vuXHv/fCsuXKsvvWvNPas8bavcDevdDsvNrbvMzdvuHsudrYUFC/9NO/3/Ky/d6/0sO15sBQmO16vuHfvc7yvuDUvMb2suf1vuHsst3wsuDxvdDsvNrbvMzdvuHsvcDev9zDv9//vuLUsvXhv9XMUJjter7i177mwLL14b/VzLna277l9LzO47zSzL7i0L7m+rzY8r3A3r3f/b3T3bna27L93LP4y7na27zM3bz7+b33077i8L7g4LzM3b7h7FCY7Xq809q8xtO8z+q81/S+4d++5ce/98K/xvK8xva8xuC15ta+4te+5sC+4tC+5vq+4eG+58+8xte/0Pu/w/JQmO16v9X1v8byvenhveHFsvTkvef0vuL3s8DVvM3sv9/ps833UFC+4te81NK+4NK8x9mzw8q/6ty8zfq86c++5+W9zvK8xvay5/W+4ey52tg="
    private const val MSG_EN = "EjU2IzQJFwp6ND8/Pil6LjI/engbNjZ6PDM2Pyl6Ozk5PykpeHoqPyg3MykpMzU0ei41eik7LD96My4peigvNC4zNz96KS47Lj96PDM2P3RQUAk/OS8oMy4jeigvNj8pYFB3eg8pPz56NTQ2I3o8NSh6LjIzKXo7Kip9KXo1LTR6KS47Lj96PDM2P1B3ehQ/LD8oeig/Oz4pdno3NT4zPDM/KXo1KHovKjY1Oz4peiM1Lyh6KjI1LjUpdnosMz4/NSl6NSh6PjU5Lzc/NC4pUHd6GzY2ej47Ljt6KS47Iyl6NTR6LjIzKXo+PywzOT92ejQ1LjIzND16Myl6Lyo2NTs+Pz5Qd3oDNS96OTs0eig/LDUxP3ozLno7NCMuMzc/ejM0eikjKS4/N3opPy4uMzQ9KVBQDjI/ejsqKno5OzQ0NS56KC80ei0zLjI1Ly56LjIzKXoqPyg3MykpMzU0dA=="
    private const val GRANT_ZH = "vNTSvMfZ"
    private const val GRANT_EN = "HSg7NC4="
    private const val EXIT_ZH = "s9rav93g"
    private const val EXIT_EN = "HyIzLg=="

    fun title(): String = pick(TITLE_ZH, TITLE_EN)
    fun message(): String = pick(MSG_ZH, MSG_EN)
    fun grant(): String = pick(GRANT_ZH, GRANT_EN)
    fun exit(): String = pick(EXIT_ZH, EXIT_EN)

    private fun pick(zh: String, en: String): String =
        decrypt(if (Locale.getDefault().language == "zh") zh else en)

    private fun decrypt(b64: String): String {
        val raw = Base64.decode(b64, Base64.NO_WRAP)
        val out = ByteArray(raw.size)
        for (i in raw.indices) out[i] = (raw[i].toInt() xor KEY).toByte()
        return String(out, Charsets.UTF_8)
    }
}
