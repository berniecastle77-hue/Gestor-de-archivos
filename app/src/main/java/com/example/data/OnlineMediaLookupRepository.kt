package com.example.data

import android.graphics.BitmapFactory
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class ParsedTrackQuery(
  val title: String,
  val artist: String?,
  val album: String?,
)

data class OnlineLyricsCandidate(
  val id: String,
  val trackName: String,
  val artistName: String,
  val albumName: String?,
  val durationSec: Int?,
  val isInstrumental: Boolean,
  val syncedLyrics: String?,
  val plainLyrics: String?,
  val source: String = "LRCLIB",
) {
  val hasSynced: Boolean get() = !syncedLyrics.isNullOrBlank()
  val bestText: String get() = syncedLyrics?.takeIf { it.isNotBlank() } ?: plainLyrics.orEmpty()
  val previewSnippet: String
    get() = bestText.lines()
      .map { it.replace(Regex("""\[[^\]]+]"""), "").trim() }
      .filter { it.isNotBlank() }
      .take(3)
      .joinToString(" · ")
}

data class OnlineCoverCandidate(
  val id: String,
  val title: String,
  val artist: String,
  val album: String?,
  val artworkUrl: String,
  val thumbUrl: String,
  val source: String,
  val resolutionLabel: String,
)

data class OnlineAutoLookupResult(
  val lyricsText: String? = null,
  val lyricsSynced: Boolean = false,
  val lyricsSource: String? = null,
  val coverUpdated: Boolean = false,
)

// --- Retrofit DTOs (reflected via KotlinJsonAdapterFactory) ---

internal data class LrclibRecordDto(
  val id: Long? = null,
  val trackName: String? = null,
  val artistName: String? = null,
  val albumName: String? = null,
  val duration: Double? = null,
  val instrumental: Boolean? = null,
  val plainLyrics: String? = null,
  val syncedLyrics: String? = null,
)

internal data class ItunesSearchResponseDto(
  val resultCount: Int? = null,
  val results: List<ItunesTrackDto> = emptyList(),
)

internal data class ItunesTrackDto(
  val trackId: Long? = null,
  val trackName: String? = null,
  val artistName: String? = null,
  val collectionName: String? = null,
  val artworkUrl100: String? = null,
  val artworkUrl60: String? = null,
)

internal data class MusicBrainzReleaseSearchDto(
  val releases: List<MusicBrainzReleaseDto> = emptyList(),
)

internal data class MusicBrainzReleaseDto(
  val id: String? = null,
  val title: String? = null,
  @Json(name = "artist-credit") val artistCredit: List<MusicBrainzArtistCreditDto>? = null,
)

internal data class MusicBrainzArtistCreditDto(
  val name: String? = null,
)

// --- Retrofit API interfaces ---

internal interface LrclibApi {
  @GET("api/get")
  suspend fun getExact(
    @Query("track_name") trackName: String,
    @Query("artist_name") artistName: String,
    @Query("album_name") albumName: String? = null,
    @Query("duration") duration: Int? = null,
  ): Response<LrclibRecordDto>

  @GET("api/search")
  suspend fun searchByQuery(
    @Query("q") q: String? = null,
    @Query("track_name") trackName: String? = null,
    @Query("artist_name") artistName: String? = null,
    @Query("album_name") albumName: String? = null,
  ): Response<List<LrclibRecordDto>>
}

internal interface ItunesSearchApi {
  @GET("search")
  suspend fun searchSongs(
    @Query("term") term: String,
    @Query("entity") entity: String = "song",
    @Query("limit") limit: Int = 10,
  ): Response<ItunesSearchResponseDto>
}

internal interface MusicBrainzApi {
  @GET("ws/2/release/")
  suspend fun searchReleases(
    @Query("query") query: String,
    @Query("fmt") fmt: String = "json",
    @Query("limit") limit: Int = 6,
  ): Response<MusicBrainzReleaseSearchDto>
}

class OnlineMediaLookupRepository {

  companion object {
    private const val USER_AGENT =
      "GestorArchivosPlus/1.0 (https://github.com/berniecastle77-hue/Gestor-de-archivos)"

    private val NOISE_BRACKETS = Regex(
      """(\s*[\[(](official(\s+(music\s+)?video|\s+audio)?|lyrics?|letra|audio|hd|hq|4k|remaster(ed)?(\s+\d{4})?|visualizer|live|feat\.?[^)\]]*|ft\.?[^)\]]*)[\])])""",
      RegexOption.IGNORE_CASE,
    )
    private val TRACK_PREFIX = Regex("""^\s*\d{1,3}\s*[-._)]\s*""")

    fun cleanTrackTitle(raw: String): String {
      var s = raw.trim()
      s = s.replace(TRACK_PREFIX, "")
      s = s.replace(NOISE_BRACKETS, "")
      s = s.replace('_', ' ').replace(Regex("""\s{2,}"""), " ").trim()
      return s.ifBlank { raw.trim() }
    }

    fun parseTrackQuery(fileName: String, metadata: AudioTrackMetadata?): ParsedTrackQuery {
      val baseName = fileName.substringBeforeLast('.').ifBlank { fileName }
      val metaTitle = metadata?.title?.trim()?.takeIf { it.isNotBlank() }
      val metaArtist = metadata?.artist?.trim()?.takeIf { it.isNotBlank() }
      val metaAlbum = metadata?.album?.trim()?.takeIf { it.isNotBlank() }

      if (metaTitle != null && metaArtist != null) {
        return ParsedTrackQuery(
          title = cleanTrackTitle(metaTitle),
          artist = metaArtist,
          album = metaAlbum,
        )
      }

      val sourceForSplit = metaTitle ?: baseName
      val cleaned = cleanTrackTitle(sourceForSplit)
      val separators = listOf(" - ", " – ", " — ")
      for (sep in separators) {
        val idx = cleaned.indexOf(sep)
        if (idx > 0 && idx < cleaned.length - sep.length) {
          val left = cleaned.substring(0, idx).trim()
          val right = cleaned.substring(idx + sep.length).trim()
          if (left.isNotBlank() && right.isNotBlank()) {
            return ParsedTrackQuery(
              title = right,
              artist = metaArtist ?: left,
              album = metaAlbum,
            )
          }
        }
      }

      return ParsedTrackQuery(
        title = cleaned,
        artist = metaArtist,
        album = metaAlbum,
      )
    }

    fun upgradeItunesArtworkUrl(rawUrl: String?, size: Int = 600): String? {
      if (rawUrl.isNullOrBlank()) return null
      return rawUrl
        .replace(Regex("""/\d+x\d+bb\."""), "/${size}x${size}bb.")
        .replace("http://", "https://")
    }
  }

  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val okHttp: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .addInterceptor { chain ->
      val req = chain.request().newBuilder()
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json")
        .build()
      chain.proceed(req)
    }
    .build()

  private val lrclibApi: LrclibApi = Retrofit.Builder()
    .baseUrl("https://lrclib.net/")
    .client(okHttp)
    .addConverterFactory(MoshiConverterFactory.create(moshi))
    .build()
    .create(LrclibApi::class.java)

  private val itunesApi: ItunesSearchApi = Retrofit.Builder()
    .baseUrl("https://itunes.apple.com/")
    .client(okHttp)
    .addConverterFactory(MoshiConverterFactory.create(moshi))
    .build()
    .create(ItunesSearchApi::class.java)

  private val musicBrainzApi: MusicBrainzApi = Retrofit.Builder()
    .baseUrl("https://musicbrainz.org/")
    .client(okHttp)
    .addConverterFactory(MoshiConverterFactory.create(moshi))
    .build()
    .create(MusicBrainzApi::class.java)

  suspend fun searchLyrics(
    title: String?,
    artist: String?,
    album: String? = null,
    durationSec: Int? = null,
    freeQuery: String? = null,
  ): Result<List<OnlineLyricsCandidate>> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanTitle = title?.trim()?.takeIf { it.isNotBlank() }
      val cleanArtist = artist?.trim()?.takeIf { it.isNotBlank() }
      val cleanAlbum = album?.trim()?.takeIf { it.isNotBlank() }
      val cleanQ = freeQuery?.trim()?.takeIf { it.isNotBlank() }
        ?: listOfNotNull(cleanArtist, cleanTitle).joinToString(" ").trim()

      require(cleanQ.isNotBlank() || cleanTitle != null) {
        "Escribe un título o artista para buscar letras"
      }

      coroutineScope {
        val exactDeferred = async {
          if (cleanTitle != null && cleanArtist != null) {
            runCatching {
              val resp = lrclibApi.getExact(
                trackName = cleanTitle,
                artistName = cleanArtist,
                albumName = cleanAlbum,
                duration = durationSec?.takeIf { it > 0 },
              )
              if (resp.isSuccessful) resp.body() else null
            }.getOrNull()
          } else {
            null
          }
        }

        val searchDeferred = async {
          runCatching {
            val resp = if (cleanTitle != null && cleanArtist != null && freeQuery.isNullOrBlank()) {
              lrclibApi.searchByQuery(trackName = cleanTitle, artistName = cleanArtist)
            } else {
              lrclibApi.searchByQuery(q = cleanQ)
            }
            if (resp.isSuccessful) resp.body().orEmpty() else emptyList()
          }.getOrDefault(emptyList())
        }

        val combined = buildList {
          exactDeferred.await()?.let { add(it) }
          addAll(searchDeferred.await())
        }

        val fallbackSearch = if (combined.isEmpty() && cleanQ.isNotBlank()) {
          runCatching {
            lrclibApi.searchByQuery(q = cleanQ).takeIf { it.isSuccessful }?.body().orEmpty()
          }.getOrDefault(emptyList())
        } else {
          emptyList()
        }

        val allRecords = (combined + fallbackSearch)
          .filter { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }
          .distinctBy { it.id ?: "${it.trackName}|${it.artistName}|${it.duration}".hashCode().toLong() }

        val candidates = allRecords.mapIndexed { idx, rec ->
          OnlineLyricsCandidate(
            id = (rec.id ?: idx.toLong()).toString(),
            trackName = rec.trackName?.ifBlank { cleanTitle ?: "Sin título" } ?: (cleanTitle ?: "Sin título"),
            artistName = rec.artistName?.ifBlank { "Artista desconocido" } ?: "Artista desconocido",
            albumName = rec.albumName?.takeIf { it.isNotBlank() },
            durationSec = rec.duration?.toInt(),
            isInstrumental = rec.instrumental == true,
            syncedLyrics = rec.syncedLyrics?.takeIf { it.isNotBlank() },
            plainLyrics = rec.plainLyrics?.takeIf { it.isNotBlank() },
            source = "LRCLIB",
          )
        }

        candidates.sortedWith(
          compareByDescending<OnlineLyricsCandidate> { it.hasSynced }
            .thenBy { cand ->
              if (durationSec != null && durationSec > 0 && cand.durationSec != null) {
                kotlin.math.abs(cand.durationSec - durationSec)
              } else {
                9999
              }
            }
        )
      }
    }
  }

  suspend fun searchCoverArt(
    title: String?,
    artist: String?,
    album: String? = null,
    freeQuery: String? = null,
  ): Result<List<OnlineCoverCandidate>> = withContext(Dispatchers.IO) {
    runCatching {
      val term = freeQuery?.trim()?.takeIf { it.isNotBlank() }
        ?: listOfNotNull(
          artist?.trim()?.takeIf { it.isNotBlank() },
          title?.trim()?.takeIf { it.isNotBlank() },
          album?.trim()?.takeIf { it.isNotBlank() },
        ).joinToString(" ").trim()

      require(term.isNotBlank()) { "Escribe el nombre de la canción o álbum" }

      coroutineScope {
        val itunesDeferred = async {
          runCatching {
            val resp = itunesApi.searchSongs(term = term)
            if (!resp.isSuccessful) return@runCatching emptyList()
            resp.body()?.results.orEmpty().mapNotNull { track ->
              val thumb = track.artworkUrl100 ?: track.artworkUrl60 ?: return@mapNotNull null
              val hiRes = upgradeItunesArtworkUrl(thumb, 600) ?: return@mapNotNull null
              OnlineCoverCandidate(
                id = "itunes_${track.trackId ?: hiRes.hashCode()}",
                title = track.trackName?.ifBlank { term } ?: term,
                artist = track.artistName?.ifBlank { "Desconocido" } ?: "Desconocido",
                album = track.collectionName?.takeIf { it.isNotBlank() },
                artworkUrl = hiRes,
                thumbUrl = upgradeItunesArtworkUrl(thumb, 200) ?: thumb,
                source = "iTunes",
                resolutionLabel = "600×600",
              )
            }
          }.getOrDefault(emptyList())
        }

        val mbDeferred = async {
          runCatching {
            val mbQuery = buildString {
              val t = album?.takeIf { it.isNotBlank() } ?: title?.takeIf { it.isNotBlank() } ?: term
              append("release:\"").append(t.replace("\"", "")).append('"')
              if (!artist.isNullOrBlank()) {
                append(" AND artist:\"").append(artist.replace("\"", "")).append('"')
              }
            }
            val resp = musicBrainzApi.searchReleases(query = mbQuery)
            if (!resp.isSuccessful) return@runCatching emptyList()
            resp.body()?.releases.orEmpty().mapNotNull { rel ->
              val mbid = rel.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
              val artistName = rel.artistCredit
                ?.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
                ?.joinToString(", ")
                ?.ifBlank { null }
                ?: artist
                ?: "Varios artistas"
              OnlineCoverCandidate(
                id = "caa_$mbid",
                title = rel.title?.ifBlank { term } ?: term,
                artist = artistName,
                album = rel.title,
                artworkUrl = "https://coverartarchive.org/release/$mbid/front-500",
                thumbUrl = "https://coverartarchive.org/release/$mbid/front-250",
                source = "CoverArt",
                resolutionLabel = "500px",
              )
            }
          }.getOrDefault(emptyList())
        }

        val itunes = itunesDeferred.await()
        val mb = mbDeferred.await()
        (itunes + mb).distinctBy { it.artworkUrl }
      }
    }
  }

  suspend fun downloadImageBytes(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
    runCatching {
      val request = Request.Builder()
        .url(url)
        .header("User-Agent", USER_AGENT)
        .build()
      okHttp.newCall(request).execute().use { response ->
        require(response.isSuccessful) { "No disponible (${response.code})" }
        val bytes = response.body?.bytes() ?: error("Imagen vacía")
        require(bytes.isNotEmpty()) { "Imagen vacía" }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        require(opts.outWidth > 0 && opts.outHeight > 0) { "El recurso no es una imagen válida" }
        bytes
      }
    }
  }
}
