package com.smartsnap.app.ai

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/**
 * Byte-level BPE tokenizer compatible with OpenAI CLIP and MobileCLIP-S0.
 * Reads the unextracted `bpe_simple_vocab_16e6.txt.gz` file directly.
 *
 * Vocabulary layout:
 * - 256 base byte tokens
 * - 256 end-of-word (`</w>`) byte tokens
 * - 48,894 BPE merge tokens
 * - 49406: <|startoftext|>
 * - 49407: <|endoftext|>
 * - 0: padding token
 */
class ClipTokenizer private constructor(
    private val encoder: Map<String, Int>,
    private val bpeRanks: Map<Pair<String, String>, Int>,
) {
    private val byteEncoder: Map<Int, Char> = buildBytesToUnicode()
    private val bpeCache = ConcurrentHashMap<String, List<String>>()

    init {
        bpeCache[START_OF_TEXT] = listOf(START_OF_TEXT)
        bpeCache[END_OF_TEXT] = listOf(END_OF_TEXT)
    }

    /**
     * Tokenizes [text] into a fixed-length [LongArray] (default 77 tokens) suitable for ONNX input.
     */
    fun tokenize(text: String, contextLength: Int = CONTEXT_LENGTH): LongArray {
        require(contextLength >= 2) { "contextLength must be at least 2" }

        val cleaned = text
            .trim()
            .replace(WHITESPACE_REGEX, " ")
            .lowercase(Locale.ROOT)

        val tokenIds = LongArray(contextLength) { PAD_TOKEN.toLong() }
        tokenIds[0] = START_OF_TEXT_TOKEN.toLong()

        var writeIndex = 1
        val maxContentTokens = contextLength - 1

        if (cleaned.isNotEmpty()) {
            for (match in TOKEN_REGEX.findAll(cleaned)) {
                val utf8Bytes = match.value.toByteArray(StandardCharsets.UTF_8)
                val encodedToken = buildString(utf8Bytes.size) {
                    for (b in utf8Bytes) {
                        val unsigned = b.toInt() and 0xFF
                        append(byteEncoder.getValue(unsigned))
                    }
                }
                for (bpePiece in bpe(encodedToken)) {
                    val id = encoder[bpePiece] ?: continue
                    if (writeIndex >= maxContentTokens) break
                    tokenIds[writeIndex++] = id.toLong()
                }
                if (writeIndex >= maxContentTokens) break
            }
        }

        tokenIds[writeIndex] = END_OF_TEXT_TOKEN.toLong()
        return tokenIds
    }

    private fun bpe(token: String): List<String> {
        bpeCache[token]?.let { return it }

        if (token.isEmpty()) return emptyList()

        val word = MutableList(token.length) { i ->
            if (i == token.length - 1) "${token[i]}</w>" else token[i].toString()
        }

        var pairs = getPairs(word)
        if (pairs.isEmpty()) {
            val single = listOf("$token</w>")
            bpeCache[token] = single
            return single
        }

        while (true) {
            val bigram = pairs.minByOrNull { bpeRanks[it] ?: Int.MAX_VALUE } ?: break
            if (!bpeRanks.containsKey(bigram)) break

            val (first, second) = bigram
            val newWord = ArrayList<String>(word.size)
            var i = 0
            while (i < word.size) {
                val nextFirst = indexOfFrom(word, first, i)
                if (nextFirst == -1) {
                    newWord.addAll(word.subList(i, word.size))
                    break
                }
                newWord.addAll(word.subList(i, nextFirst))
                i = nextFirst

                if (word[i] == first && i < word.size - 1 && word[i + 1] == second) {
                    newWord.add(first + second)
                    i += 2
                } else {
                    newWord.add(word[i])
                    i += 1
                }
            }

            word.clear()
            word.addAll(newWord)
            if (word.size == 1) break
            pairs = getPairs(word)
        }

        val result = word.toList()
        bpeCache[token] = result
        return result
    }

    private fun getPairs(word: List<String>): Set<Pair<String, String>> {
        if (word.size < 2) return emptySet()
        val pairs = HashSet<Pair<String, String>>(word.size)
        var prev = word[0]
        for (i in 1 until word.size) {
            val current = word[i]
            pairs.add(prev to current)
            prev = current
        }
        return pairs
    }

    private fun indexOfFrom(list: List<String>, target: String, startIndex: Int): Int {
        for (i in startIndex until list.size) {
            if (list[i] == target) return i
        }
        return -1
    }

    companion object {
        const val CONTEXT_LENGTH: Int = 77
        const val PAD_TOKEN: Int = 0
        const val START_OF_TEXT: String = "<|startoftext|>"
        const val END_OF_TEXT: String = "<|endoftext|>"
        const val START_OF_TEXT_TOKEN: Int = 49406
        const val END_OF_TEXT_TOKEN: Int = 49407
        const val VOCAB_SIZE: Int = 49408

        private const val MERGES_END_INDEX: Int = 49152 - 256 - 2 + 1 // 48895 (48,894 merges after header)

        private val WHITESPACE_REGEX = Regex("""\s+""")
        private val TOKEN_REGEX = Regex(
            """<\|startoftext\|>|<\|endoftext\|>|'s|'t|'re|'ve|'m|'ll|'d|[\p{L}]+|[\p{N}]|[^\s\p{L}\p{N}]+""",
            RegexOption.IGNORE_CASE,
        )

        /**
         * Loads the tokenizer from a gzipped `bpe_simple_vocab_16e6.txt.gz` stream.
         * Closes the provided stream after reading.
         */
        fun fromGzipStream(inputStream: InputStream): ClipTokenizer {
            val lines = ArrayList<String>(MERGES_END_INDEX + 1)
            GZIPInputStream(inputStream).use { gzip ->
                BufferedReader(InputStreamReader(gzip, StandardCharsets.UTF_8)).use { reader ->
                    var line = reader.readLine()
                    while (line != null && lines.size < MERGES_END_INDEX) {
                        lines.add(line)
                        line = reader.readLine()
                    }
                }
            }
            return fromVocabLines(lines)
        }

        internal fun fromVocabLines(lines: List<String>): ClipTokenizer {
            val endIndex = minOf(lines.size, MERGES_END_INDEX)
            val merges = ArrayList<Pair<String, String>>(maxOf(0, endIndex - 1))
            for (i in 1 until endIndex) {
                val parts = lines[i].split(' ')
                if (parts.size == 2) {
                    merges.add(parts[0] to parts[1])
                }
            }

            val baseChars = buildBytesToUnicode().values.map { it.toString() }
            val vocab = ArrayList<String>(VOCAB_SIZE)
            vocab.addAll(baseChars)
            for (ch in baseChars) {
                vocab.add("$ch</w>")
            }
            for ((first, second) in merges) {
                vocab.add(first + second)
            }
            vocab.add(START_OF_TEXT)
            vocab.add(END_OF_TEXT)

            val encoder = HashMap<String, Int>(vocab.size)
            vocab.forEachIndexed { index, token -> encoder[token] = index }

            val bpeRanks = HashMap<Pair<String, String>, Int>(merges.size)
            merges.forEachIndexed { index, pair -> bpeRanks[pair] = index }

            return ClipTokenizer(encoder = encoder, bpeRanks = bpeRanks)
        }

        private fun buildBytesToUnicode(): Map<Int, Char> {
            val bytes = ArrayList<Int>(256)
            for (b in '!'.code..'~'.code) bytes.add(b)
            for (b in 0xA1..0xAC) bytes.add(b)
            for (b in 0xAE..0xFF) bytes.add(b)

            val chars = ArrayList<Int>(bytes)
            var extra = 0
            for (b in 0..255) {
                if (b !in bytes) {
                    bytes.add(b)
                    chars.add(256 + extra)
                    extra++
                }
            }

            val map = LinkedHashMap<Int, Char>(256)
            for (i in bytes.indices) {
                map[bytes[i]] = chars[i].toChar()
            }
            return map
        }
    }
}
