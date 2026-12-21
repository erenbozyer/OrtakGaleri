package com.example.ortakgaleri.domain.command

import com.example.ortakgaleri.domain.log.PatternTraceRecorder
import com.example.ortakgaleri.domain.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.util.UUID

enum class CommandStatus(val label: String) {
    PENDING("Bekliyor"),
    RUNNING("Çalışıyor"),
    SUCCEEDED("Tamamlandı"),
    FAILED("Hata"),
    CANCELLED("İptal Edildi")
}

/**
 * Command pattern: Encapsulates a transfer operation for queueing, cancellation, and retry.
 */
interface Command {
    val id: String
    val title: String
    val kind: String
    suspend fun execute()
    fun cancel()
}

data class CommandEntry(
    val id: String,
    val title: String,
    val kind: String,
    val status: CommandStatus,
    val errorMessage: String? = null
)

class CommandQueue(
    private val clock: Clock,
    private val traceRecorder: PatternTraceRecorder? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val commands = linkedMapOf<String, Command>()
    private val jobs = linkedMapOf<String, Job>()
    private val _entries = MutableStateFlow<List<CommandEntry>>(emptyList())
    val entries: StateFlow<List<CommandEntry>> = _entries.asStateFlow()

    fun enqueue(command: Command, delayDuration: Duration = Duration.ZERO): String {
        commands[command.id] = command
        updateEntry(
            CommandEntry(
                id = command.id,
                title = command.title,
                kind = command.kind,
                status = CommandStatus.PENDING
            )
        )
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Command",
            component = "CommandQueue",
            detail = "Kuyruğa eklendi: ${command.title} (gecikme=${delayDuration.seconds}s)"
        )
        launchCommand(command, delayDuration)
        return command.id
    }

    private fun launchCommand(command: Command, delayDuration: Duration) {
        val job = scope.launch {
            try {
                if (!delayDuration.isZero && !delayDuration.isNegative) {
                    delay(delayDuration.toMillis())
                }
                setStatus(command.id, CommandStatus.RUNNING)
                command.execute()
                setStatus(command.id, CommandStatus.SUCCEEDED)
                traceRecorder?.record(
                    timestamp = clock.now(),
                    patternName = "Command",
                    component = command::class.simpleName ?: "Command",
                    detail = "Tamamlandı: ${command.title}"
                )
            } catch (_: CancellationException) {
                setStatus(command.id, CommandStatus.CANCELLED)
            } catch (t: Throwable) {
                setStatus(command.id, CommandStatus.FAILED, t.message ?: "Bilinmeyen hata")
                traceRecorder?.record(
                    timestamp = clock.now(),
                    patternName = "Command",
                    component = command::class.simpleName ?: "Command",
                    detail = "Başarısız: ${command.title} (${t.message})"
                )
            }
        }
        jobs[command.id] = job
    }

    fun cancel(commandId: String): Boolean {
        val command = commands[commandId] ?: return false
        command.cancel()
        jobs[commandId]?.cancel()
        setStatus(commandId, CommandStatus.CANCELLED)
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Command",
            component = "CommandQueue",
            detail = "İptal edildi: ${command.title}"
        )
        return true
    }

    fun retry(commandId: String): Boolean {
        val command = commands[commandId] ?: return false
        jobs[commandId]?.cancel()
        setStatus(commandId, CommandStatus.PENDING, error = null)
        traceRecorder?.record(
            timestamp = clock.now(),
            patternName = "Command",
            component = "CommandQueue",
            detail = "Yeniden deneniyor: ${command.title}"
        )
        launchCommand(command, Duration.ZERO)
        return true
    }

    private fun setStatus(id: String, status: CommandStatus, error: String? = null) {
        val current = _entries.value.toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            current[idx] = current[idx].copy(status = status, errorMessage = error)
            _entries.value = current
        }
    }

    private fun updateEntry(entry: CommandEntry) {
        val current = _entries.value.toMutableList()
        val idx = current.indexOfFirst { it.id == entry.id }
        if (idx >= 0) {
            current[idx] = entry
        } else {
            current.add(0, entry)
        }
        _entries.value = current
    }

    companion object {
        fun newId(prefix: String): String = "$prefix-${UUID.randomUUID().toString().take(6)}"
    }
}

class UploadCommand(
    override val id: String = CommandQueue.newId("up"),
    override val title: String,
    private val action: suspend () -> Unit
) : Command {
    override val kind: String = "Yükleme"
    @Volatile
    private var cancelled = false

    override suspend fun execute() {
        if (cancelled) throw CancellationException("Upload cancelled")
        action()
    }

    override fun cancel() {
        cancelled = true
    }
}

class DownloadCommand(
    override val id: String = CommandQueue.newId("dl"),
    override val title: String,
    private val action: suspend () -> Unit
) : Command {
    override val kind: String = "İndirme"
    @Volatile
    private var cancelled = false

    override suspend fun execute() {
        if (cancelled) throw CancellationException("Download cancelled")
        action()
    }

    override fun cancel() {
        cancelled = true
    }
}
