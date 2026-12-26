package io.github.a7exturcan.metrophone

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class CallPhase {
    NONE,
    RINGING,
    DIALING,
    ACTIVE,
    HOLDING,
    DISCONNECTED,
}

data class ActiveCallUi(
    val phase: CallPhase = CallPhase.NONE,
    val callerName: String = "unknown",
    val callerNumber: String = "",
    val muted: Boolean = false,
    val speakerOn: Boolean = false,
    val bluetoothOn: Boolean = false,
    val connectedAtMs: Long = 0L,
    val isDemo: Boolean = false,
)

object CallBus {
    private val _state = MutableStateFlow(ActiveCallUi())
    val state: StateFlow<ActiveCallUi> = _state

    @Volatile
    var service: MetroInCallService? = null

    @Volatile
    var liveCall: Call? = null

    fun update(transform: (ActiveCallUi) -> ActiveCallUi) {
        _state.value = transform(_state.value)
    }

    fun startDemoIncoming(name: String, number: String) {
        _state.value = ActiveCallUi(
            phase = CallPhase.RINGING,
            callerName = name,
            callerNumber = number,
            isDemo = true,
        )
    }

    fun answer() {
        val c = liveCall
        if (c != null) {
            c.answer(0)
        } else if (_state.value.isDemo) {
            _state.value = _state.value.copy(
                phase = CallPhase.ACTIVE,
                speakerOn = true,
                connectedAtMs = System.currentTimeMillis(),
            )
        }
    }

    fun declineOrEnd() {
        val c = liveCall
        if (c != null) {
            if (c.details.state == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
        } else {
            _state.value = ActiveCallUi(phase = CallPhase.DISCONNECTED)
        }
    }

    fun toggleMute() {
        val next = !_state.value.muted
        service?.setMuted(next)
        _state.value = _state.value.copy(muted = next)
    }

    fun toggleSpeaker() {
        val next = !_state.value.speakerOn
        service?.setAudioRoute(if (next) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
        _state.value = _state.value.copy(speakerOn = next, bluetoothOn = if (next) false else _state.value.bluetoothOn)
    }

    fun toggleBluetooth() {
        val next = !_state.value.bluetoothOn
        service?.setAudioRoute(if (next) CallAudioState.ROUTE_BLUETOOTH else CallAudioState.ROUTE_EARPIECE)
        _state.value = _state.value.copy(bluetoothOn = next, speakerOn = if (next) false else _state.value.speakerOn)
    }

    fun toggleHold() {
        val c = liveCall
        val cur = _state.value
        if (c != null) {
            if (cur.phase == CallPhase.HOLDING) c.unhold() else c.hold()
        } else if (cur.isDemo) {
            _state.value = cur.copy(
                phase = if (cur.phase == CallPhase.HOLDING) CallPhase.ACTIVE else CallPhase.HOLDING,
            )
        }
    }

    fun playDtmf(ch: Char) {
        liveCall?.playDtmfTone(ch)
        liveCall?.stopDtmfTone()
    }
}

class MetroInCallService : InCallService() {
    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            syncCall(call)
        }
    }

    override fun onBind(intent: Intent?): android.os.IBinder? {
        CallBus.service = this
        return super.onBind(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallBus.service = this
        CallBus.liveCall = call
        call.registerCallback(callCallback)
        syncCall(call)
        val ui = Intent(this, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(ui)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        if (CallBus.liveCall == call) {
            CallBus.liveCall = null
            CallBus.update { ActiveCallUi(phase = CallPhase.DISCONNECTED) }
        }
    }

    @Deprecated("Deprecated in Android API")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        if (audioState == null) return
        CallBus.update {
            it.copy(
                muted = audioState.isMuted,
                speakerOn = audioState.route == CallAudioState.ROUTE_SPEAKER,
                bluetoothOn = audioState.route == CallAudioState.ROUTE_BLUETOOTH,
            )
        }
    }

    private fun syncCall(call: Call) {
        val number = call.details.handle?.schemeSpecificPart.orEmpty()
        val name = call.details.callerDisplayName?.takeIf { it.isNotBlank() } ?: number.ifBlank { "unknown" }
        val phase = when (call.details.state) {
            Call.STATE_RINGING -> CallPhase.RINGING
            Call.STATE_DIALING, Call.STATE_CONNECTING -> CallPhase.DIALING
            Call.STATE_ACTIVE -> CallPhase.ACTIVE
            Call.STATE_HOLDING -> CallPhase.HOLDING
            else -> CallPhase.DISCONNECTED
        }
        CallBus.update { prev ->
            prev.copy(
                phase = phase,
                callerName = name,
                callerNumber = number,
                connectedAtMs = if (phase == CallPhase.ACTIVE && prev.connectedAtMs == 0L) System.currentTimeMillis() else prev.connectedAtMs,
                isDemo = false,
            )
        }
    }
}
