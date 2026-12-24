package com.fh.multimedia.ai

import com.fh.multimedia.data.model.SpeakerRole
import com.fh.multimedia.data.model.VoiceEmotion
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

data class CharacterMemoryNode(
    val clusterId: String,
    val seriesKey: String,
    val displayName: String,
    val speakerRole: SpeakerRole,
    val dominantEmotion: VoiceEmotion,
    val faceBodyEmbedding: FloatArray,
    val visualSummary: String,
    var salience: Float = 1.0f,
    val recentLines: MutableList<String> = mutableListOf(),
    var lastSeenEpoch: Long = System.currentTimeMillis()
)

data class TranscriptTurn(
    val pageIndex: Int,
    val panelIndex: Int,
    val clusterId: String,
    val characterName: String,
    val role: SpeakerRole,
    val emotion: VoiceEmotion,
    val text: String
)

/**
 * Persistent Salience-Weighted Character Memory Hub inspired by:
 * - Kronic90/Mimirs-Memory-Hub (persistent human-like character memory with salience decay & emotion carry)
 * - Alex2772/kuni (RAG/memory recall across turns)
 * - ragavsachdeva/magi v2/v3 (chapter-wide character bank & continuous "<Speaker>: utterance" transcript)
 */
object CharacterMemoryHub {

    private val seriesCharacterBanks = ConcurrentHashMap<String, MutableList<CharacterMemoryNode>>()
    private val chapterTranscripts = ConcurrentHashMap<String, MutableList<TranscriptTurn>>()

    fun findBestMatchingCharacter(
        seriesKey: String,
        embedding: FloatArray,
        preferredRole: SpeakerRole? = null,
        minSimilarity: Float = 0.81f
    ): CharacterMemoryNode? {
        if (embedding.isEmpty()) return null
        val bank = seriesCharacterBanks[seriesKey] ?: return null
        var best: CharacterMemoryNode? = null
        var bestScore = minSimilarity

        synchronized(bank) {
            for (node in bank) {
                val sim = cosineSimilarity(embedding, node.faceBodyEmbedding)
                val roleBonus = if (preferredRole != null && sameGenderFamily(preferredRole, node.speakerRole)) 0.04f else 0f
                val effective = sim + roleBonus
                if (effective >= bestScore) {
                    bestScore = effective
                    best = node
                }
            }
        }
        return best
    }

    fun upsertCharacterMemory(
        seriesKey: String,
        suggestedName: String,
        role: SpeakerRole,
        emotion: VoiceEmotion,
        embedding: FloatArray,
        visualSummary: String,
        spokenLine: String
    ): CharacterMemoryNode {
        val bank = seriesCharacterBanks.getOrPut(seriesKey) { mutableListOf() }
        synchronized(bank) {
            // Apply gentle human-like salience decay before strengthening active speaker (Mimir pattern)
            for (n in bank) {
                n.salience = (n.salience * 0.97f).coerceAtLeast(0.15f)
            }

            val existing = if (embedding.isNotEmpty()) {
                bank.maxByOrNull { node ->
                    val sim = cosineSimilarity(embedding, node.faceBodyEmbedding)
                    if (sameGenderFamily(role, node.speakerRole)) sim else sim - 0.12f
                }?.takeIf { cosineSimilarity(embedding, it.faceBodyEmbedding) >= 0.81f }
            } else null

            if (existing != null) {
                // Blend updated visual embedding softly (EMA) so character Re-ID stays resilient across angles
                if (embedding.size == existing.faceBodyEmbedding.size) {
                    for (i in embedding.indices) {
                        existing.faceBodyEmbedding[i] =
                            (existing.faceBodyEmbedding[i] * 0.72f) + (embedding[i] * 0.28f)
                    }
                    normalizeInPlace(existing.faceBodyEmbedding)
                }
                existing.salience = (existing.salience + 1.0f).coerceAtMost(25f)
                existing.lastSeenEpoch = System.currentTimeMillis()
                if (spokenLine.isNotBlank()) {
                    existing.recentLines.add(spokenLine.take(90))
                    if (existing.recentLines.size > 6) existing.recentLines.removeAt(0)
                }
                return existing
            }

            val cleanName = suggestedName.ifBlank { role.label }
            val clusterId = "char_${bank.size + 1}"
            val node = CharacterMemoryNode(
                clusterId = clusterId,
                seriesKey = seriesKey,
                displayName = cleanName,
                speakerRole = role,
                dominantEmotion = emotion,
                faceBodyEmbedding = embedding.copyOf(),
                visualSummary = visualSummary,
                salience = 1.5f
            )
            if (spokenLine.isNotBlank()) {
                node.recentLines.add(spokenLine.take(90))
            }
            bank.add(node)
            if (bank.size > 18) {
                // Consolidate: prune lowest-salience background extra
                val dropIdx = bank.indices.minByOrNull { bank[it].salience } ?: 0
                bank.removeAt(dropIdx)
            }
            bumpCastUpdate()
            return node
        }
    }

    private val _castUpdateCounter = kotlinx.coroutines.flow.MutableStateFlow(0)
    val castUpdateCounter: kotlinx.coroutines.flow.StateFlow<Int>
        get() = _castUpdateCounter

    fun bumpCastUpdate() {
        _castUpdateCounter.value = _castUpdateCounter.value + 1
    }

    fun recordTranscriptTurns(chapterKey: String, turns: List<TranscriptTurn>) {
        if (turns.isEmpty()) return
        val log = chapterTranscripts.getOrPut(chapterKey) { mutableListOf() }
        synchronized(log) {
            turns.forEach { t ->
                val already = log.any { it.pageIndex == t.pageIndex && it.panelIndex == t.panelIndex && it.text == t.text }
                if (!already) log.add(t)
            }
            while (log.size > 48) log.removeAt(0)
        }
    }

    /**
     * Generates a Magi-style continuous dialogue transcript summary for LLM narrative continuity.
     */
    fun getRecentTranscriptContext(chapterKey: String, maxLines: Int = 8): String {
        val log = chapterTranscripts[chapterKey] ?: return ""
        synchronized(log) {
            return log.takeLast(maxLines).joinToString("\n") { turn ->
                "<${turn.characterName} (${turn.role.label}, ${turn.emotion.label})>: ${turn.text}"
            }
        }
    }

    fun getAllCastSummary(preferredSeriesKey: String = "", maxCast: Int = 24): List<CharacterMemoryNode> {
        val preferred = preferredSeriesKey.trim().lowercase()
        val combined = mutableListOf<CharacterMemoryNode>()
        if (preferred.isNotBlank()) {
            seriesCharacterBanks[preferred]?.let { bank ->
                synchronized(bank) { combined += bank.sortedByDescending { it.salience } }
            }
        }
        val seenIds = combined.map { it.clusterId }.toHashSet()
        seriesCharacterBanks.entries
            .filter { it.key != preferred }
            .forEach { (_, bank) ->
                synchronized(bank) {
                    bank.sortedByDescending { it.salience }.forEach { node ->
                        if (seenIds.add(node.clusterId)) combined += node
                    }
                }
            }
        return combined.take(maxCast)
    }

    fun getTopCastSummary(seriesKey: String, maxCast: Int = 6): List<CharacterMemoryNode> {
        val bank = seriesCharacterBanks[seriesKey] ?: return emptyList()
        synchronized(bank) {
            return bank.sortedByDescending { it.salience }.take(maxCast)
        }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na) * sqrt(nb)
        return if (denom > 1e-6f) (dot / denom).coerceIn(-1f, 1f) else 0f
    }

    private fun normalizeInPlace(vec: FloatArray) {
        var norm = 0f
        for (v in vec) norm += v * v
        val s = sqrt(norm)
        if (s > 1e-6f) {
            for (i in vec.indices) vec[i] /= s
        }
    }

    private fun sameGenderFamily(a: SpeakerRole, b: SpeakerRole): Boolean {
        val fem = setOf(SpeakerRole.ADULT_FEMALE, SpeakerRole.YOUNG_WOMAN, SpeakerRole.CUTE_GIRL, SpeakerRole.GIRL, SpeakerRole.ELDER_FEMALE)
        val mal = setOf(SpeakerRole.ADULT_MALE, SpeakerRole.YOUNG_MAN, SpeakerRole.VILLAIN_MALE, SpeakerRole.BOY, SpeakerRole.ELDER)
        return (a in fem && b in fem) || (a in mal && b in mal) || a == b
    }
}
