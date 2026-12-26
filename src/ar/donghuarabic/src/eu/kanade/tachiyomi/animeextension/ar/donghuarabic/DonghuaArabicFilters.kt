package eu.kanade.tachiyomi.animeextension.ar.donghuarabic

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

internal object DonghuaArabicFilters {

    open class ValueFilter(
        name: String,
        private val options: Array<Pair<String, String>>,
    ) : AnimeFilter.Select<String>(name, options.map { it.first }.toTypedArray()) {
        fun value(): String = options[state].second
    }

    class StatusFilter : ValueFilter("الحالة", STATUS)
    class SortFilter : ValueFilter("ترتيب حسب", SORT)
    class GenreFilter : ValueFilter("التصنيف", GENRES)

    private val STATUS = arrayOf(
        "الكل" to "all",
        "مستمر" to "ongoing",
        "مكتمل" to "completed",
        "أفلام" to "movie",
    )

    private val SORT = arrayOf(
        "★ التقييم" to "rating",
        "الأحدث" to "latest",
        "أبجدي" to "title",
    )

    private val GENRES = arrayOf(
        "كل التصنيفات" to "",
        "2d" to "2d",
        "Mecha" to "Mecha",
        "cultivation" to "cultivation",
        "xianxia" to "xianxia",
        "أساطير" to "أساطير",
        "أكشن" to "أكشن",
        "أنظمة الغش" to "أنظمة الغش",
        "إثارة" to "إثارة",
        "إنتقال لعالم آخر" to "إنتقال لعالم آخر",
        "إنتقام" to "إنتقام",
        "إيسكاي" to "إيسكاي",
        "الزراعة" to "الزراعة",
        "بناء مملكة" to "بناء مملكة",
        "تاريخي" to "تاريخي",
        "تشويق" to "تشويق",
        "تناسخ" to "تناسخ",
        "حرب" to "حرب",
        "حروب" to "حروب",
        "حريم" to "حريم",
        "خارق للطبيعة" to "خارق للطبيعة",
        "خيال" to "خيال",
        "خيال علمي" to "خيال علمي",
        "خيال مضلم" to "خيال مضلم",
        "دراما" to "دراما",
        "رعب" to "رعب",
        "رومانسي" to "رومانسي",
        "زراع" to "زراع",
        "زراعة" to "زراعة",
        "عسكري" to "عسكري",
        "غموض" to "غموض",
        "فانتازيا" to "فانتازيا",
        "فنتازيا" to "فنتازيا",
        "فنون قتالية" to "فنون قتالية",
        "قوى خارقة" to "قوى خارقة",
        "قوي خارقة" to "قوي خارقة",
        "كوميدي" to "كوميدي",
        "ما بعد الكارثة" to "ما بعد الكارثة",
        "مغامرات" to "مغامرات",
        "مغامرة" to "مغامرة",
        "مكائد سياسية" to "مكائد سياسية",
        "نهاية العالم" to "نهاية العالم",
        "ووشيا" to "ووشيا",
    )

    val FILTER_LIST: AnimeFilterList
        get() = AnimeFilterList(StatusFilter(), GenreFilter(), SortFilter())

    fun searchParameters(filters: AnimeFilterList): SearchParameters {
        val status = filters.filterIsInstance<StatusFilter>().firstOrNull()?.value() ?: "all"
        val genre = filters.filterIsInstance<GenreFilter>().firstOrNull()?.value().orEmpty()
        val sort = filters.filterIsInstance<SortFilter>().firstOrNull()?.value() ?: "rating"
        return SearchParameters(status, genre, sort)
    }

    data class SearchParameters(
        val status: String,
        val genre: String,
        val sort: String,
    )
}
