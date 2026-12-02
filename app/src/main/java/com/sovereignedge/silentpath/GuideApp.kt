package com.sovereignedge.silentpath

import android.app.Application
import com.sovereignedge.silentpath.ai.ClaudeService
import com.sovereignedge.silentpath.ai.Generator
import com.sovereignedge.silentpath.data.ContentPack
import com.sovereignedge.silentpath.data.Draft
import com.sovereignedge.silentpath.data.Kind
import com.sovereignedge.silentpath.data.Playthrough
import com.sovereignedge.silentpath.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class GuideApp : Application() {
    lateinit var repo: Repo
    lateinit var secrets: SecretStore
    lateinit var settings: Settings
    lateinit var claude: ClaudeService
    lateinit var generator: Generator
    lateinit var steam: com.sovereignedge.silentpath.sync.SteamSync

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The player's own map picture, copied into app storage when they import one. */
    val mapFile: File get() = File(filesDir, "map.jpg")

    /** Which achievements prove which walkthrough step, shipped beside the pack. */
    val achievementRules: List<com.sovereignedge.silentpath.sync.AchievementRule> by lazy {
        runCatching { assets.open("content/achievements.json").bufferedReader().use { it.readText() } }
            .map(com.sovereignedge.silentpath.sync.AchievementRule::parse).getOrDefault(emptyList())
    }

    /** The network map from the built-in pack, read once. */
    val graph: com.sovereignedge.silentpath.data.WebGraph by lazy {
        runCatching { ContentPack.read(this).graph }.getOrDefault(com.sovereignedge.silentpath.data.WebGraph.EMPTY)
    }

    override fun onCreate() {
        super.onCreate()
        secrets = SecretStore(this)
        settings = Settings(this, secrets)
        repo = Repo(this)
        claude = ClaudeService(settings)
        generator = Generator(scope, repo, settings, claude)
        steam = com.sovereignedge.silentpath.sync.SteamSync(scope, repo) { achievementRules }
        loadBuiltInGuide()
        scope.launch(Dispatchers.IO) { ensureActivePlaythrough() }
    }

    /**
     * Keeps a playthrough open whenever one exists: after a backup is restored (settings are not backed up) or the
     * open one is deleted, the most recently created one takes over instead of the app looking empty.
     */
    suspend fun ensureActivePlaythrough() = withContext(Dispatchers.IO) {
        val active = settings.current.activePlaythrough
        if (active != 0L && repo.playthroughNow(active) != null) return@withContext
        settings.setActivePlaythrough(repo.playthroughsNow().maxByOrNull { it.created }?.id ?: 0L)
    }

    /** Loads the bundled guide on first run and after an update that carries a newer one. */
    fun loadBuiltInGuide(force: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val pack = ContentPack.read(this@GuideApp)
                if (force || pack.version > settings.current.packVersion) {
                    repo.importPack(pack.rows)
                    settings.setPackVersion(pack.version)
                }
            }.onFailure { android.util.Log.e("SilentPath", "Built-in guide failed to load", it) }
        }
    }

    /**
     * Debug builds only: a realistic playthrough on the built-in guide, for store screenshots: a first run partway
     * into Level C, with a couple of side places found and a note in the journal.
     */
    suspend fun seedShowcase() {
        val setup = com.sovereignedge.silentpath.data.Setup(
            styles = listOf("first", "explore"),
            goals = com.sovereignedge.silentpath.data.Style.goalsFor(listOf("first", "explore")),
            ending = "true",
        )
        val id = repo.savePlaythrough(Playthrough(0, "Night shift", setup.styleLine(), setup.buildLine(), "", System.currentTimeMillis(), setup))
        settings.setActivePlaythrough(id)
        val story = com.sovereignedge.silentpath.sync.Catchup.story(repo.entriesNow(Kind.STORY, id))
        story.take((story.size * 0.4).toInt()).forEach { repo.setEntryDone(id, it.id, true) }
        Kind.NETWORK.flatMap { repo.entriesNow(it, id) }.filter { it.region == "Level D" }.forEach { repo.setEntryDone(id, it.id, true) }
        repo.addJournalNote(id, "Numbers station page won't play. Try Scavenger without the slash.")
    }

    /** Debug builds only: obviously fake rows for looking at the screens without spending API credit. */
    suspend fun seedDemo() {
        val note = "Placeholder row for trying the app; not real game content."
        repo.addDrafts(Kind.STORY, (1..3).map { Draft("Story path", "Sample step $it", note, "Level D") } + (4..5).map { Draft("Story path", "Sample step $it", note, "Level C") })
        repo.addDrafts(Kind.SITE, (1..4).map { Draft("Optional", "Sample site $it", "Placeholder site.", if (it < 3) "Level D" else "Level C", address = "https://sample$it.ettdi") })
        repo.addDrafts(Kind.PUZZLE, (1..2).map { Draft("Story path", "Sample puzzle $it", "Placeholder puzzle.", "Level D") })
        repo.addDrafts(Kind.REFERENCE, listOf("Users", "Tips").flatMap { c -> (1..2).map { Draft(c, "Sample ${c.lowercase()} $it", "Placeholder facts.") } })
        val playthrough = repo.savePlaythrough(Playthrough(0, "Sample run", "First run", "", "", 0))
        settings.setActivePlaythrough(playthrough)
        repo.entriesNow(Kind.STORY).firstOrNull()?.let {
            repo.setEntryDone(playthrough, it.id, true)
            repo.setBody(it.id, "## Sample step\n\n**What's here**\n1. This is **placeholder** text.\n2. Real pages come from the built-in guide.", com.sovereignedge.silentpath.data.Source.USER)
        }
    }
}
