package com.example.data.local

/**
 * Namaz sonrası tesbihat rehberindeki tek bir adımı temsil eder.
 */
data class TesbihatStep(
    val id: String,
    val title: String,
    val arabic: String,
    val transliteration: String,
    val meaning: String,
    val targetCount: Int
) {
    val isCountedStep: Boolean
        get() = targetCount > 1
}

/**
 * Namaz sonrası tesbihat adımlarının ilerleme durumu (saf ve test edilebilir).
 */
data class TesbihatProgressState(
    val steps: List<TesbihatStep> = TesbihatCatalog.steps,
    val currentStepIndex: Int = 0,
    val currentCount: Int = 0,
    val isCompleted: Boolean = false
) {
    val currentStep: TesbihatStep?
        get() = steps.getOrNull(currentStepIndex)

    val totalSteps: Int
        get() = steps.size

    val overallFraction: Float
        get() {
            if (steps.isEmpty()) return 0f
            if (isCompleted) return 1f
            val step = currentStep ?: return 0f
            val stepFraction = if (step.targetCount > 0) {
                (currentCount.toFloat() / step.targetCount.toFloat()).coerceIn(0f, 1f)
            } else 0f
            return ((currentStepIndex + stepFraction) / steps.size.toFloat()).coerceIn(0f, 1f)
        }

    fun incrementCount(): TesbihatProgressState {
        if (isCompleted) return this
        val step = currentStep ?: return copy(isCompleted = true)
        val nextCount = currentCount + 1
        return if (nextCount >= step.targetCount) {
            advanceToNextStep()
        } else {
            copy(currentCount = nextCount)
        }
    }

    fun advanceToNextStep(): TesbihatProgressState {
        if (steps.isEmpty()) return copy(isCompleted = true)
        val nextIndex = currentStepIndex + 1
        return if (nextIndex >= steps.size) {
            copy(
                currentStepIndex = steps.lastIndex,
                currentCount = steps.last().targetCount,
                isCompleted = true
            )
        } else {
            copy(
                currentStepIndex = nextIndex,
                currentCount = 0,
                isCompleted = false
            )
        }
    }

    fun previousStep(): TesbihatProgressState {
        if (isCompleted) {
            return copy(
                currentStepIndex = steps.lastIndex.coerceAtLeast(0),
                currentCount = 0,
                isCompleted = false
            )
        }
        val prevIndex = (currentStepIndex - 1).coerceAtLeast(0)
        return copy(
            currentStepIndex = prevIndex,
            currentCount = 0,
            isCompleted = false
        )
    }

    fun reset(): TesbihatProgressState = TesbihatProgressState(steps = steps)
}

/**
 * Diyanet'in yaygın kabul gören namaz sonrası tesbihat sırası ve metinleri.
 */
object TesbihatCatalog {
    val steps: List<TesbihatStep> = listOf(
        TesbihatStep(
            id = "istigfar",
            title = "İstiğfar",
            arabic = "أَسْتَغْفِرُ اللهَ",
            transliteration = "Estağfirullah (3 kez)",
            meaning = "Allah'tan bağışlanma dilerim.",
            targetCount = 3
        ),
        TesbihatStep(
            id = "allahumme_entesselam",
            title = "Allahümme entesselâm",
            arabic = "اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ، تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ",
            transliteration = "Allahümme entesselâmü ve minkesselâm. Tebârekte yâ zel-celâli vel-ikrâm.",
            meaning = "Allah'ım! Sen esenlik sahibisin, esenlik Sendendir. Ey celâl ve ikram sahibi, Sen ne yücesin.",
            targetCount = 1
        ),
        TesbihatStep(
            id = "ayetel_kursi",
            title = "Âyetel Kürsî",
            arabic = "اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ الْحَيُّ الْقَيُّومُ ۚ لَا تَأْخُذُهُ سِنَةٌ وَلَا نَوْمٌ ۚ لَّهُ مَا فِي السَّمَاوَاتِ وَمَا فِي الْأَرْضِ ۗ مَن ذَا الَّذِي يَشْفَعُ عِندَهُ إِلَّا بِإِذْنِهِ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَيْءٍ مِّنْ عِلْمِهِ إِلَّا بِمَا شَاءَ ۚ وَسِعَ كُرْسِيُّهُ السَّمَاوَاتِ وَالْأَرْضَ ۖ وَلَا يَئُودُهُ حِفْظُهُمَا ۚ وَهُوَ الْعَلِيُّ الْعَظِيمُ",
            transliteration = "Allâhü lâ ilâhe illâ hüvel hayyül kayyûm. Lâ te'huzühû sinetün velâ nevm. Lehû mâ fis-semâvâti ve mâ fil-ard. Men zellezî yeşfeu indehû illâ bi-iznih. Ya'lemü mâ beyne eydîhim ve mâ halfehüm. Velâ yühîtûne bi-şey'in min ilmihî illâ bimâ şâe. Vesia kürsiyyühüs-semâvâti vel-ard. Velâ yeûdühû hıfzuhümâ ve hüvel aliyyül azîm.",
            meaning = "Allah, kendisinden başka hiçbir ilah olmayandır. Diridir, kayyumdur. Göklerde ve yerde ne varsa O'nundur. O'nun kürsüsü gökleri ve yeri kuşatmıştır. O, yücedir, büyüktür.",
            targetCount = 1
        ),
        TesbihatStep(
            id = "subhanallah",
            title = "Sübhanallah",
            arabic = "سُبْحَانَ اللهِ",
            transliteration = "Sübhanallah (33 kez)",
            meaning = "Allah her türlü eksiklikten uzaktır.",
            targetCount = 33
        ),
        TesbihatStep(
            id = "elhamdulillah",
            title = "Elhamdülillah",
            arabic = "الْحَمْدُ لِلَّهِ",
            transliteration = "Elhamdülillah (33 kez)",
            meaning = "Hamd ve şükür Allah'a mahsustur.",
            targetCount = 33
        ),
        TesbihatStep(
            id = "allahu_ekber",
            title = "Allahu ekber",
            arabic = "اللهُ أَكْبَرُ",
            transliteration = "Allahu ekber (33 kez)",
            meaning = "Allah en büyüktür.",
            targetCount = 33
        ),
        TesbihatStep(
            id = "tevhid_duasi",
            title = "Lâ ilâhe illallâhu vahdehû",
            arabic = "لَا إِلَٰهَ إِلَّا اللهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَىٰ كُلِّ شَيْءٍ قَدِيرٌ",
            transliteration = "Lâ ilâhe illallâhü vahdehû lâ şerîke leh. Lehül mülkü ve lehül hamdü ve hüve alâ külli şey'in kadîr.",
            meaning = "Allah'tan başka ilah yoktur; O tektir, ortağı yoktur. Mülk O'nundur, hamd O'nadır ve O her şeye gücü yetendir.",
            targetCount = 1
        ),
        TesbihatStep(
            id = "namaz_duasi",
            title = "Namaz Duası",
            arabic = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ ۝ رَبَّنَا اغْفِرْ لِي وَلِوَالِدَيَّ وَلِلْمُؤْمِنِينَ يَوْمَ يَقُومُ الْحِسَابُ",
            transliteration = "Rabbenâ âtinâ fid-dünyâ haseneten ve fil-âhirati haseneten ve kınâ azâben-nâr. Rabbenağfirlî ve li-vâlideyye ve lil-mü'minîne yevme yekûmül hisâb.",
            meaning = "Rabbimiz! Bize dünyada ve ahirette iyilik ver, bizi ateş azabından koru. Hesabın görüleceği gün beni, anne babamı ve müminleri bağışla.",
            targetCount = 1
        )
    )
}
