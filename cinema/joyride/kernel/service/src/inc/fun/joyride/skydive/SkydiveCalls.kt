package inc.`fun`.joyride.skydive

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors

/** A single queue owns the JS heap. The peer can only supply data, never source. */
internal class SkydiveCalls(
    context: Context, private val trace: SessionTrace, private val send: (String) -> Unit,
    private val activate: () -> Unit, private val end: (Outcome) -> Unit,
    private val dispatch: (String, JSONObject, (Boolean) -> Unit) -> Unit,
) : AutoCloseable {
    enum class Outcome { FINISHED, FAILED, ACCESS_DENIED, LIMITED, PLATFORM, AUTH, THROTTLE, TRANSPORT, SCHEMA, PEER_CLOSED, MISMATCH }
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "Skydive-protocol") }.asCoroutineDispatcher()
    private val scope = CoroutineScope(worker + SupervisorJob())
    private val main = Handler(Looper.getMainLooper())
    private val alarms = mutableMapOf<Long, Runnable>()
    private var js: QuickJs? = null
    // QuickJs.evaluate suspends. Even on one dispatcher a second coroutine
    // can replace the pending message, or close the engine between jobs.
    private val evaluating = Mutex()
    private val initialized = CompletableDeferred<Boolean>()
    private val installed = CompletableDeferred<Boolean>()
    private lateinit var pump: ByteArray
    private var current = ""
    @Volatile private var closed = false

    init {
        scope.launch {
            try {
                val engine = QuickJs.create(worker)
                js = engine
                engine.function("randomUUID") { UUID.randomUUID().toString() }
                engine.function("takeMessage") { current }
                engine.function("utf8Size") { (it[0] as String).toByteArray().size }
                engine.function("reportValidation") { args ->
                    if (!closed) trace.validation(args[0] as String, args[1] as String)
                    Unit
                }
                engine.function("protocolReady") { installed.complete(true); Unit }
                engine.function("activate") { if (!closed) main.post(activate); Unit }
                engine.function("endCall") { args ->
                    val outcome = when {
                        args[1] == true -> Outcome.ACCESS_DENIED
                        args.getOrNull(2) == true -> Outcome.LIMITED
                        args.getOrNull(3) == true -> Outcome.PLATFORM
                        args.getOrNull(4) == "SKYDIVE_CLOSED" -> Outcome.PEER_CLOSED
                        args.getOrNull(4) == "SKYDIVE_MISMATCH" -> Outcome.MISMATCH
                        args.getOrNull(4) == "SKYDIVE_AUTH" -> Outcome.AUTH
                        args.getOrNull(4) == "SKYDIVE_THROTTLE" -> Outcome.THROTTLE
                        args.getOrNull(4) == "SKYDIVE_TRANSPORT" -> Outcome.TRANSPORT
                        args.getOrNull(4) == "SKYDIVE_SCHEMA" -> Outcome.SCHEMA
                        args[0] == true -> Outcome.FAILED
                        else -> Outcome.FINISHED
                    }
                    if (!closed) main.post { end(outcome) }
                    Unit
                }
                engine.function("sendMessage") { if (!closed) send(it[0] as String) }
                engine.function("alarm") { args ->
                    val id = (args[0] as Number).toLong()
                    val task = Runnable { post("alarm", id = id) }
                    alarms[id] = task
                    main.postDelayed(task, (args[1] as Number).toLong())
                    Unit
                }
                engine.function("cancelAlarm") { args ->
                    alarms.remove((args[0] as Number).toLong())?.let { main.removeCallbacks(it) }
                    Unit
                }
                engine.function("dispatch") { args ->
                    val id = (args[0] as Number).toLong()
                    val method = args[1] as String
                    val params = JSONObject(args[2] as String)
                    main.post { if (!closed) dispatch(method, params) { post("reply", it, id) } }
                    Unit
                }
                fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }
                // Node imports are supplied by the embedded host in peer.mjs.
                val code = listOf("commands", "android", "session", "peer").joinToString("\n") { name ->
                    asset("skydive/$name.mjs").lineSequence().filterNot { it.startsWith("import ") }
                        .joinToString("\n") { it.removePrefix("export ") }
                }
                engine.evaluate<Unit>("const timing = " + asset("skydive/timing.json") + ";\n" + code + "\nvoid 0;")
                pump = engine.compile("pump()", "message.js")
                initialized.complete(true)
            } catch (e: Exception) {
                initialized.complete(false)
                installed.complete(false)
                android.util.Log.e("Joyride", "Protocol initialization failed " + e.javaClass.simpleName)
                main.post { end(Outcome.FAILED) }
            }
        }
    }

    // Remote descriptions can open the channel immediately. Wait for the JS
    // session to bind this answer before allowing the first packet through.
    suspend fun prepare(config: JSONObject): Boolean {
        if (closed) return false
        post("start", config)
        return withTimeout(5000) { installed.await() } && !closed
    }

    fun post(type: String, value: Any? = null, id: Long = 0) {
        if (closed) return
        scope.launch {
            if (!initialized.await() || closed) return@launch
            evaluating.withLock {
                if (closed) return@withLock
                if (type == "alarm") alarms.remove(id)
                current = JSONObject().put("type", type).put("value", value).put("id", id).toString()
                try { js?.evaluate<Unit>(pump) }
                catch (_: Exception) { main.post { end(Outcome.FAILED) } }
                finally { current = "" }
            }
        }
    }

    override fun close() {
        closed = true
        installed.complete(false)
        scope.launch {
            initialized.await()
            evaluating.withLock {
                alarms.values.forEach { main.removeCallbacks(it) }
                js?.close()
            }
            worker.close()
        }
    }
}
