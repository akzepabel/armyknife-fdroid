package de.akzepabel.armyknife.tools.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.akzepabel.armyknife.ui.components.Vibration

/** Alarm firing, notification actions (Stop, Pause, Cancel), and re-arming after a reboot. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        when (intent.action) {
            ACTION_FIRE -> {
                val t = TimerRepository.state.value.find(id)
                if (t?.talk != null) {
                    // A talk warning or its end: vibrate only, then arm the next one.
                    if (t.running) Vibration.alarm(TalkSignal.pattern(t.talkPhase(TimerRepository.now())))
                    TimerRepository.resync()
                } else if (t?.pomo == null) TimerScheduler.ring(context, id)
                // A Pomodoro phase ended: the next one starts, with a short chime instead of the alarm.
                else if (TimerRepository.catchUp()) {
                    val pending = goAsync()
                    PomoChime.play(context) { pending.finish() }
                }
            }
            ACTION_STOP -> TimerRepository.remove(id)
            ACTION_PAUSE -> TimerRepository.pause(id)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> TimerRepository.resync()
        }
    }

    companion object {
        const val ACTION_FIRE = "de.akzepabel.armyknife.timer.FIRE"
        const val ACTION_STOP = "de.akzepabel.armyknife.timer.STOP"
        const val ACTION_PAUSE = "de.akzepabel.armyknife.timer.PAUSE"
        const val EXTRA_ID = "id"
    }
}

/** How each talk signal feels: one long pulse, two, then three at the end. */
object TalkSignal {
    fun pattern(phase: TalkPhase): LongArray = when (phase) {
        TalkPhase.Main, TalkPhase.First -> longArrayOf(0, 600)
        TalkPhase.Last -> longArrayOf(0, 400, 250, 400)
        TalkPhase.Over -> longArrayOf(0, 400, 250, 400, 250, 400)
    }
}
