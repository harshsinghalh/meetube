    // Observe the already playing MeeTune session. A style change neither resolves a stream
    // nor requests audio focus. Only an explicit new playback/queue operation takes ownership.
    private var host: Player? = null
    private var hostQueue: (() -> List<Track>)? = null
    private var hostCommand: java.util.function.Consumer<String>? = null
    private var hostTracks: List<Track> = emptyList()
    private var connecting = false
    val inherited get() = host != null
    private val hostListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (player !== host) return
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED)) {
                hostTracks = hostQueue?.invoke().orEmpty()
            }
            publish()
        }
    }

    fun inherit(player: Player, tracks: () -> List<Track>, command: java.util.function.Consumer<String>) {
        val incoming = tracks()
        if (incoming.isEmpty()) return connect()
        detachInherited()
        ticker?.cancel()
        host = player
        hostTracks = incoming
        hostQueue = tracks
        hostCommand = command
        player.addListener(hostListener)
        publish()
    }

    fun detachInherited() {
        val old = host ?: return
        old.removeListener(hostListener)
        host = null
        hostQueue = null
        hostCommand = null
        hostTracks = emptyList()
        ticker?.cancel()
        _state.value = PlaybackState()
        publish()
    }

    private fun takeQueue() {
        val old = host ?: return
        val songs = hostTracks
        val at = old.currentPosition.coerceAtLeast(0)
        val wanted = old.playWhenReady
        detachInherited()
        old.pause()
        with { c ->
            c.setMediaItems(items(songs), 0, at)
            c.prepare()
            c.playWhenReady = wanted
        }
    }

    fun pauseForLighting() {
        detachInherited()
        controller?.pause()
    }

    private fun transport(command: (Player) -> Unit) {
        val current = host
        if (current != null) command(current) else with(command)
    }
