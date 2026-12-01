package app.aryan447.mpvium.repository.chapters

import android.content.Context
import android.util.Log
import app.aryan447.mpvium.repository.wyzie.WyzieSearchRepository
import app.aryan447.mpvium.utils.media.MediaInfoParser
import dev.vivvvek.seeker.Segment
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class ChaptersDbEntry(
  val name: String,
  val startSeconds: Float,
)

private sealed interface CachedChapters {
  data class Present(val entries: List<ChaptersDbEntry>) : CachedChapters
  data object None : CachedChapters
}

@Serializable
private data class ChaptersDbSearchResponse(
  val results: List<ChaptersDbSearchResult> = emptyList(),
)

@Serializable
private data class ChaptersDbSearchResult(
  val id: String,
  val title: String = "",
  val type: String = "",
  val year: String? = null,
  val episodeCount: Int = 0,
)

@Serializable
private data class ChaptersDbShowResponse(
  val id: String = "",
  val title: String = "",
  val type: String = "",
  val chapters: List<ChaptersDbChapterSet> = emptyList(),
  val episodes: List<ChaptersDbEpisode> = emptyList(),
)

@Serializable
private data class ChaptersDbEpisode(
  val id: String,
  val slug: String = "",
  val title: String = "",
)

@Serializable
private data class ChaptersDbEpisodeResponse(
  val chapters: List<ChaptersDbChapterSet> = emptyList(),
)

@Serializable
private data class ChaptersDbChapterSet(
  val id: String = "",
  val entries: List<ChaptersDbRawEntry> = emptyList(),
  val upvotes: Int = 0,
  val downvotes: Int = 0,
)

@Serializable
private data class ChaptersDbRawEntry(
  val time: String = "",
  val name: String = "",
)

/**
 * Fetches community chapter markers from ChaptersDB (`https://chaptersdb.com/api/v1`)
 * and caches successful lookups in memory and on disk so previously fetched chapters
 * remain available offline.
 */
class ChaptersDbRepository(
  private val context: Context,
  private val client: OkHttpClient,
  private val json: Json,
) {
  companion object {
    private const val TAG = "ChaptersDbRepository"
    private const val BASE_URL = "https://chaptersdb.com/api/v1"
    private const val DISK_CACHE_FILE_NAME = "chaptersdb_cache_v1.json"

    fun normalizeKey(title: String): String =
      title.lowercase(Locale.ROOT)
        .replace(Regex("""[^\p{L}\p{N}]"""), "")
        .trim()

    fun parseTimestampSeconds(raw: String): Float? {
      val trimmed = raw.trim()
      if (trimmed.isEmpty()) return null
      val parts = trimmed.split(':')
      return runCatching {
        when (parts.size) {
          3 -> parts[0].toFloat() * 3600f + parts[1].toFloat() * 60f + parts[2].toFloat()
          2 -> parts[0].toFloat() * 60f + parts[1].toFloat()
          1 -> parts[0].toFloat()
          else -> null
        }
      }.getOrNull()?.takeIf { it >= 0f && it.isFinite() }
    }
  }

  private val cache = ConcurrentHashMap<String, CachedChapters>()
  private val inflight = ConcurrentHashMap<String, Mutex>()
  private val diskFile = File(context.filesDir, DISK_CACHE_FILE_NAME)
  private val diskMutex = Mutex()
  private var diskLoaded = false

  fun toSegments(entries: List<ChaptersDbEntry>): List<Segment> =
    entries.mapIndexed { index, entry ->
      Segment(
        name = entry.name.ifBlank { "Chapter ${index + 1}" },
        start = entry.startSeconds,
      )
    }

  suspend fun getChapters(
    mediaTitle: String,
    forceRefresh: Boolean = false,
  ): List<ChaptersDbEntry> {
    if (mediaTitle.isBlank()) return emptyList()
    val key = normalizeKey(mediaTitle)

    if (!forceRefresh) {
      when (val cached = cache[key]) {
        is CachedChapters.Present -> return cached.entries
        is CachedChapters.None -> return emptyList()
        null -> Unit
      }

      ensureDiskLoaded()
      when (val cached = cache[key]) {
        is CachedChapters.Present -> return cached.entries
        is CachedChapters.None -> return emptyList()
        null -> Unit
      }
    }

    val mutex = inflight.getOrPut(key) { Mutex() }
    return try {
      mutex.withLock {
        if (!forceRefresh) {
          when (val cached = cache[key]) {
            is CachedChapters.Present -> return@withLock cached.entries
            is CachedChapters.None -> return@withLock emptyList()
            null -> Unit
          }
        }
        val fetched = fetchFromApi(mediaTitle)
        if (fetched.isNotEmpty()) {
          cache[key] = CachedChapters.Present(fetched)
          persistDisk()
        } else {
          cache[key] = CachedChapters.None
        }
        fetched
      }
    } finally {
      inflight.remove(key, mutex)
    }
  }

  private suspend fun ensureDiskLoaded() {
    if (diskLoaded) return
    diskMutex.withLock {
      if (diskLoaded) return
      withContext(Dispatchers.IO) {
        try {
          if (diskFile.exists()) {
            val raw = diskFile.readText()
            if (raw.isNotBlank()) {
              val stored = json.decodeFromString<Map<String, List<ChaptersDbEntry>>>(raw)
              stored.forEach { (k, v) ->
                if (v.isNotEmpty()) cache.putIfAbsent(k, CachedChapters.Present(v))
              }
            }
          }
        } catch (e: Exception) {
          Log.w(TAG, "Failed to read ChaptersDB disk cache", e)
        }
      }
      diskLoaded = true
    }
  }

  private suspend fun persistDisk() {
    val snapshot: Map<String, List<ChaptersDbEntry>> = diskMutex.withLock {
      cache.entries.mapNotNull { (key, value) ->
        (value as? CachedChapters.Present)?.let { key to it.entries }
      }.toMap()
    }
    withContext(Dispatchers.IO) {
      try {
        diskFile.writeText(json.encodeToString(snapshot))
      } catch (e: Exception) {
        Log.w(TAG, "Failed to persist ChaptersDB disk cache", e)
      }
    }
  }

  private suspend fun fetchFromApi(mediaTitle: String): List<ChaptersDbEntry> =
    withContext(Dispatchers.IO) {
      val parsed = MediaInfoParser.parse(mediaTitle)
      if (parsed.title.isBlank()) return@withContext emptyList()

      val searchTitle = WyzieSearchRepository.TITLE_ALIASES[parsed.title.lowercase().trim()] ?: parsed.title
      val isTv = parsed.type == "tv" || parsed.season != null || parsed.episode != null
      val preferredType = if (isTv) "tv" else "movie"

      var results = querySearch(searchTitle, preferredType)
      if (results.isEmpty() && searchTitle != parsed.title) {
        results = querySearch(parsed.title, preferredType)
      }
      if (results.isEmpty()) {
        results = querySearch(searchTitle, null)
      }
      if (results.isEmpty()) return@withContext emptyList()

      val best = pickBestMatch(results, searchTitle, parsed.year, preferredType) ?: return@withContext emptyList()
      val show = queryShow(best.id) ?: return@withContext emptyList()

      val chapterSets = if (show.type.equals("tv", ignoreCase = true) || isTv) {
        val episode = pickEpisode(show.episodes, parsed.season, parsed.episode) ?: return@withContext emptyList()
        queryEpisodeChapters(episode.id)
      } else {
        show.chapters
      }

      val bestSet = chapterSets
        .filter { it.entries.isNotEmpty() }
        .maxByOrNull { it.upvotes - it.downvotes }
        ?: return@withContext emptyList()

      bestSet.entries
        .mapIndexedNotNull { index, raw ->
          val sec = parseTimestampSeconds(raw.time) ?: return@mapIndexedNotNull null
          ChaptersDbEntry(
            name = raw.name.trim().ifBlank { "Chapter ${index + 1}" },
            startSeconds = sec,
          )
        }
        .sortedBy { it.startSeconds }
    }

  private fun querySearch(query: String, type: String?): List<ChaptersDbSearchResult> {
    val encoded = URLEncoder.encode(query, "UTF-8")
    val url = buildString {
      append("$BASE_URL/search?q=$encoded")
      if (!type.isNullOrBlank()) append("&type=$type")
    }
    return executeGet<ChaptersDbSearchResponse>(url)?.results ?: emptyList()
  }

  private fun queryShow(showId: String): ChaptersDbShowResponse? =
    executeGet("$BASE_URL/show/${URLEncoder.encode(showId, "UTF-8")}")

  private fun queryEpisodeChapters(episodeId: String): List<ChaptersDbChapterSet> =
    executeGet<ChaptersDbEpisodeResponse>("$BASE_URL/chapters/${URLEncoder.encode(episodeId, "UTF-8")}")?.chapters
      ?: emptyList()

  private inline fun <reified T> executeGet(url: String): T? =
    runCatching {
      val req = Request.Builder().url(url).get().build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          Log.d(TAG, "ChaptersDB returned ${resp.code} for $url")
          return@runCatching null
        }
        val body = resp.body?.string().orEmpty()
        if (body.isBlank()) return@runCatching null
        json.decodeFromString<T>(body)
      }
    }.onFailure { e ->
      Log.w(TAG, "ChaptersDB request failed for $url", e)
    }.getOrNull()

  private fun pickBestMatch(
    results: List<ChaptersDbSearchResult>,
    title: String,
    year: String?,
    preferredType: String,
  ): ChaptersDbSearchResult? {
    val normTarget = normalizeKey(title)
    return results.maxByOrNull { r ->
      var score = 0
      val normTitle = normalizeKey(r.title)
      if (normTitle == normTarget) score += 100
      else if (normTitle.contains(normTarget) || normTarget.contains(normTitle)) score += 50
      if (r.type.equals(preferredType, ignoreCase = true)) score += 30
      if (!year.isNullOrBlank() && r.year == year) score += 40
      if (r.type.equals("tv", ignoreCase = true) && r.episodeCount > 0) score += 10
      score
    }
  }

  private fun pickEpisode(
    episodes: List<ChaptersDbEpisode>,
    season: Int?,
    episode: Int?,
  ): ChaptersDbEpisode? {
    if (episodes.isEmpty()) return null
    if (season != null && episode != null) {
      val sPad = season.toString().padStart(2, '0')
      val ePad = episode.toString().padStart(2, '0')
      val patterns = listOf(
        Regex("""s0?$season\s*e0?$episode\b""", RegexOption.IGNORE_CASE),
        Regex("""s${sPad}e$ePad""", RegexOption.IGNORE_CASE),
        Regex("""\b${season}x0?$episode\b""", RegexOption.IGNORE_CASE),
      )
      episodes.firstOrNull { ep ->
        val haystack = "${ep.title} ${ep.slug}"
        patterns.any { it.containsMatchIn(haystack) }
      }?.let { return it }
    }
    if (episode != null) {
      val epRegex = Regex("""(?:e|ep|episode)\s*0?$episode\b""", RegexOption.IGNORE_CASE)
      episodes.firstOrNull { epRegex.containsMatchIn("${it.title} ${it.slug}") }?.let { return it }
    }
    return null
  }
}
