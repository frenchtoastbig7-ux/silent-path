package com.sovereignedge.silentpath.ai

import com.sovereignedge.silentpath.Settings
import com.sovereignedge.silentpath.data.Kind
import com.sovereignedge.silentpath.data.Repo
import com.sovereignedge.silentpath.data.Source
import kotlinx.coroutines.CancellationException
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a running job is doing, for the progress line under a list or page. */
data class Progress(val status: String, val partial: String = "")

/** [id] ties an answer to the request that is writing it; 0 for everything else. */
data class ChatMessage(val isUser: Boolean, val text: String, val notice: Boolean = false, val id: Long = 0)

/**
 * Runs the Claude jobs on the application scope, so a list or a walkthrough keeps being written while the player
 * switches tabs. Screens watch [running] by key: "list:MISSION", "list:REFERENCE:Vehicles", "body:42", "ask".
 */
class Generator(
    private val scope: CoroutineScope,
    private val repo: Repo,
    private val settings: Settings,
    private val claude: ClaudeService,
) {
    private val jobs = mutableMapOf<String, Job>()
    private val _running = MutableStateFlow<Map<String, Progress>>(emptyMap())
    val running: StateFlow<Map<String, Progress>> = _running

    /** The outcome of the last finished job, shown once as a snackbar. */
    val message = MutableStateFlow<String?>(null)

    private var nextAnswerId = 1L
    private val _chat = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chat: StateFlow<List<ChatMessage>> = _chat

    fun cancel(key: String) {
        jobs[key]?.cancel()
    }

    /**
     * Writes or tops up a list. [region] limits it to one region of the map; [category] to one Reference section.
     * The story list is always written whole, whatever region it was asked from, so that its order stays intact.
     */
    fun generateList(kind: Kind, region: String? = null, category: String? = null) {
        val scope = region.takeIf { kind != Kind.STORY }
        run(listKey(kind, scope, category), "Asking Claude…") { report ->
            val existing = withContext(Dispatchers.IO) { repo.entriesNow(kind) }
                .filter { (scope == null || it.region == scope) && (category == null || it.category == category) }.map { it.title }
            val reply = ask(Prompts.list(kind, scope, category, existing), report, keepPartial = false).text
            val drafts = parseDrafts(reply, category ?: "General").map {
                it.copy(category = category ?: it.category, region = scope ?: it.region)
            }
            val added = repo.addDrafts(kind, drafts)
            message.value = when {
                added > 0 -> "Added $added ${if (added == 1) "entry" else "entries"}."
                drafts.isNotEmpty() -> "Nothing new: everything Claude found is already listed."
                else -> "Claude couldn't confirm anything to list. Try again later or with web search on."
            }
        }
    }

    fun writeBody(entryId: Long) {
        run(bodyKey(entryId), "Asking Claude…") { report ->
            val entry = withContext(Dispatchers.IO) { repo.entryNow(entryId) } ?: return@run
            val reply = ask(Prompts.body(entry), report, keepPartial = true)
            when {
                reply.text.isBlank() -> Unit
                // A page that stops mid-sentence must not replace a whole one. With nothing there yet, the part
                // that did arrive is better than an empty page.
                reply.complete || entry.body.isBlank() -> repo.setBody(entryId, reply.text.trim(), Source.AI)
                else -> message.value = "The reply was cut short, so the page you had was kept. Try again."
            }
        }
    }

    fun send(question: String) {
        // One answer at a time: a second question while one is streaming would have the old stream fill its bubble.
        if (jobs[ASK]?.isActive == true) return
        // A stopped answer may still be closing its stream: its empty bubble goes now, so the new one is the only one.
        _chat.update { list -> list.filterNot { it.isEmptyAnswer() } }
        val history = _chat.value.filterNot { it.notice }
        // Everything this request writes is addressed to its own bubble by id, in one atomic update, so an event
        // that arrives after a stop can never land in the answer to a newer question.
        val answer = nextAnswerId++
        _chat.update { it + ChatMessage(true, question) + ChatMessage(false, "", id = answer) }
        run(ASK, "Thinking…") { report ->
            val mine = currentCoroutineContext()[Job]
            val turns = history.map { Turn(it.isUser, it.text) } + Turn(true, question)
            val snapshot = settings.current
            // Questions are answered for the active playthrough: its play style, build and how far the player is.
            val brief = withContext(Dispatchers.IO) {
                repo.playthroughNow(snapshot.activePlaythrough)?.let {
                    Prompts.playthroughBrief(it, repo.entriesNow(Kind.STORY, it.id), repo.entriesNow(Kind.PUZZLE, it.id))
                }
            }
            try {
                claude.stream(Prompts.system(snapshot.webSearch, snapshot.spoilerFree, brief), turns) { event ->
                    // A stopped job may still deliver an event before its stream closes; it must not write into the chat.
                    // Checked on the main thread, where stopping and starting happen, so nothing can slip in between
                    // the check and the write.
                    withContext(Dispatchers.Main.immediate) {
                        if (jobs[ASK] !== mine) return@withContext
                        when (event) {
                            is ClaudeService.Event.Text -> _chat.update { list ->
                                val index = list.indexOfFirst { it.id == answer }
                                if (index < 0) list else list.toMutableList().also { it[index] = it[index].copy(text = it[index].text + event.delta) }
                            }
                            ClaudeService.Event.Searching -> report(Progress("Searching the web…"))
                            is ClaudeService.Event.Notice -> _chat.update { list ->
                                if (list.none { it.id == answer }) list else list + ChatMessage(false, event.text, notice = true)
                            }
                        }
                    }
                }
            } finally {
                // An answer that never got any text (an error or an early stop) shouldn't stay as an empty bubble.
                // Only this request's own bubble: after a stop, a newer question's is not ours to remove.
                _chat.update { list -> list.filterNot { it.id == answer && it.isEmptyAnswer() } }
            }
        }
    }

    fun clearChat() {
        cancel(ASK)
        _chat.value = emptyList()
    }

    private fun ChatMessage.isEmptyAnswer() = !isUser && !notice && text.isBlank()

    private suspend fun ask(prompt: String, report: (Progress) -> Unit, keepPartial: Boolean): ClaudeService.Reply {
        val snapshot = settings.current
        val partial = StringBuilder()
        var status = "Asking Claude…"
        var lastReport = 0L
        return claude.stream(Prompts.system(snapshot.webSearch, snapshot.spoilerFree), listOf(Turn(true, prompt))) { event ->
            currentCoroutineContext().ensureActive()
            val before = status
            when (event) {
                is ClaudeService.Event.Text -> {
                    partial.append(event.delta)
                    status = "Writing…"
                }
                ClaudeService.Event.Searching -> status = "Searching the web…"
                is ClaudeService.Event.Notice -> message.value = event.text
            }
            // The text arrives in thousands of small pieces; copying it out for the screen on each one would be
            // quadratic, so the preview is refreshed a few times a second. The finished text is saved separately.
            val now = SystemClock.elapsedRealtime()
            if (status != before || now - lastReport >= PARTIAL_INTERVAL_MS) {
                lastReport = now
                report(Progress(status, if (keepPartial) partial.toString() else ""))
            }
        }
    }

    private fun run(key: String, firstStatus: String, block: suspend (report: (Progress) -> Unit) -> Unit) {
        if (jobs[key]?.isActive == true) return
        // Started lazily so the job is registered before its body can run. A stopped job only finishes once its
        // stream closes, by which time a retry may own the key: it then leaves the newer job's entry alone.
        lateinit var job: Job
        job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block { progress -> if (jobs[key] === job) _running.update { it + (key to progress) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message.value = ClaudeService.describe(e)
            } finally {
                if (jobs[key] === job) {
                    jobs.remove(key)
                    _running.update { it - key }
                }
            }
        }
        jobs[key] = job
        _running.update { it + (key to Progress(firstStatus)) }
        job.start()
    }

    companion object {
        const val ASK = "ask"
        private const val PARTIAL_INTERVAL_MS = 150L
        fun listKey(kind: Kind, region: String? = null, category: String? = null) =
            "list:${kind.name}:${region.takeIf { kind != Kind.STORY } ?: ""}:${category ?: ""}"
        fun bodyKey(entryId: Long) = "body:$entryId"
    }
}
