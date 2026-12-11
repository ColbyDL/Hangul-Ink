package com.example.domain.model

enum class HangulDeck(
    val id: String,
    val title: String,
    val koreanSubtitle: String,
    val description: String,
    val badgeChar: String
) {
    BASIC_CONSONANTS(
        id = "basic_consonants",
        title = "Basic Consonants",
        koreanSubtitle = "기본 자음",
        description = "14 core consonants with initial & batchim sounds",
        badgeChar = "ㄱ"
    ),
    BASIC_VOWELS(
        id = "basic_vowels",
        title = "Basic Vowels",
        koreanSubtitle = "기본 모음",
        description = "10 foundational vowels built from sky, earth & human",
        badgeChar = "ㅏ"
    ),
    DOUBLE_CONSONANTS(
        id = "double_consonants",
        title = "Double Consonants",
        koreanSubtitle = "쌍자음",
        description = "5 tense fortis consonants with sharp articulation",
        badgeChar = "ㄲ"
    ),
    COMPOUND_VOWELS(
        id = "compound_vowels",
        title = "Compound Vowels",
        koreanSubtitle = "복합 모음",
        description = "11 combined vowel glides & diphthongs",
        badgeChar = "ㅘ"
    ),
    SYLLABLE_BLOCKS(
        id = "syllable_blocks",
        title = "Syllable Blocks",
        koreanSubtitle = "기본 음절",
        description = "24 essential consonant + vowel combinations",
        badgeChar = "가"
    ),
    BATCHIM_BLOCKS(
        id = "batchim_blocks",
        title = "Batchim Combinations",
        koreanSubtitle = "받침 음절",
        description = "20 final-consonant & double-batchim blocks",
        badgeChar = "한"
    );

    companion object {
        fun fromId(id: String): HangulDeck =
            entries.firstOrNull { it.id == id } ?: BASIC_CONSONANTS
    }
}

data class HangulCardContent(
    val id: String,
    val character: String,
    val deck: HangulDeck,
    val nameKorean: String,
    val roughEnglish: String,
    val phoneticCue: String,
    val finalSoundNote: String? = null,
    val mnemonic: String,
    val components: List<String> = emptyList(),
    val exampleWord: String? = null,
    val ttsText: String
)

data class StrokePoint(
    val x: Float,
    val y: Float
)

data class StrokePath(
    val points: List<StrokePoint>
)

enum class ReviewRating(val label: String, val xpReward: Int) {
    AGAIN("Again", 2),
    HARD("Hard", 8),
    GOOD("Good", 15),
    EASY("Easy", 22)
}

enum class MasteryStage(val label: String) {
    UNTOUCHED("Untouched"),
    NEEDS_WORK("Needs Work"),
    LEARNING("Learning"),
    MASTERED("Mastered")
}

data class CalligraphyRank(
    val level: Int,
    val title: String,
    val koreanTitle: String,
    val minXp: Int,
    val nextXp: Int
) {
    val progress: Float
        get() = if (nextXp <= minXp) 1f else ((0f).coerceAtLeast(1f))

    companion object {
        private val tiers = listOf(
            Triple("Novice Brush", "입문 붓", 0),
            Triple("Ink Apprentice", "먹 수련생", 120),
            Triple("Jamo Scribe", "자모 서기", 320),
            Triple("Block Artisan", "음절 장인", 650),
            Triple("Celadon Calligrapher", "청자 서예가", 1150),
            Triple("Sejong Scholar", "세종 학자", 1850),
            Triple("Hangul Master", "한글 명인", 2800)
        )

        fun forXp(xp: Int): CalligraphyRank {
            var currentIndex = 0
            for (i in tiers.indices) {
                if (xp >= tiers[i].third) currentIndex = i
            }
            val current = tiers[currentIndex]
            val nextThreshold = if (currentIndex + 1 < tiers.size) {
                tiers[currentIndex + 1].third
            } else {
                current.third + 1000
            }
            return CalligraphyRank(
                level = currentIndex + 1,
                title = current.first,
                koreanTitle = current.second,
                minXp = current.third,
                nextXp = nextThreshold
            )
        }
    }
}
