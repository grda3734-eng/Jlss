package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.MeleeId
import com.example.model.WeaponId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class SoundEngine {
    companion object {
        private const val SAMPLE_RATE = 22050
        private const val CHUNK_SAMPLES = 512
    }

    private class ActiveVoice(
        val buffer: FloatArray,
        val gain: Float,
        var index: Int = 0
    )

    @Volatile
    private var muted = false

    @Volatile
    private var running = false

    private var mixerThread: Thread? = null
    private val activeVoices = CopyOnWriteArrayList<ActiveVoice>()
    private val soundCache = ConcurrentHashMap<String, FloatArray>()
    private val prebakeStarted = AtomicBoolean(false)
    private val rng = Random(42)
    private var stepParity = 0

    init {
        startPrebakeAsync()
    }

    private fun startPrebakeAsync() {
        if (!prebakeStarted.compareAndSet(false, true)) return
        Thread({
            try {
                prebakeCoreSounds()
            } catch (_: Throwable) {
            }
        }, "StrikeZoneSoundPrebake").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
            start()
        }
    }

    fun isMuted(): Boolean = muted

    fun setMuted(muted: Boolean) {
        this.muted = muted
    }

    fun toggleMute(): Boolean {
        muted = !muted
        return muted
    }

    fun start() {
        if (running) return
        running = true
        mixerThread = Thread({
            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(max(minBufBytes, CHUNK_SAMPLES * 4))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                running = false
                return@Thread
            }

            try {
                track.play()
                val mixBuf = FloatArray(CHUNK_SAMPLES)
                val outPcm = ShortArray(CHUNK_SAMPLES)

                while (running) {
                    mixBuf.fill(0f)
                    if (!muted && activeVoices.isNotEmpty()) {
                        val toRemove = ArrayList<ActiveVoice>()
                        for (v in activeVoices) {
                            val rem = v.buffer.size - v.index
                            if (rem <= 0) {
                                toRemove.add(v)
                                continue
                            }
                            val count = min(CHUNK_SAMPLES, rem)
                            val g = v.gain
                            val src = v.buffer
                            var idx = v.index
                            for (i in 0 until count) {
                                mixBuf[i] += src[idx++] * g
                            }
                            v.index = idx
                            if (v.index >= v.buffer.size) {
                                toRemove.add(v)
                            }
                        }
                        if (toRemove.isNotEmpty()) {
                            activeVoices.removeAll(toRemove.toSet())
                        }
                    } else if (muted && activeVoices.isNotEmpty()) {
                        activeVoices.clear()
                    }

                    for (i in 0 until CHUNK_SAMPLES) {
                        val s = (mixBuf[i] * 0.72f).coerceIn(-0.98f, 0.98f)
                        outPcm[i] = (s * 32767f).toInt().toShort()
                    }
                    track.write(outPcm, 0, CHUNK_SAMPLES)
                }
            } catch (_: Throwable) {
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Throwable) {
                }
            }
        }, "StrikeZoneAudioMixer").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun release() {
        running = false
        activeVoices.clear()
        mixerThread?.interrupt()
        mixerThread = null
    }

    private fun playBuffer(key: String, gain: Float) {
        if (muted) return
        if (!running) start()
        val buf = soundCache[key] ?: return
        if (activeVoices.size > 24) {
            activeVoices.removeAt(0)
        }
        activeVoices.add(ActiveVoice(buf, gain.coerceIn(0.02f, 1.0f)))
    }

    private fun prebakeCoreSounds() {
        for (w in WeaponId.entries) {
            soundCache["shot_${w.id}_1"] = synthShot(w, isLocal = true)
            soundCache["shot_${w.id}_0"] = synthShot(w, isLocal = false)
            if (w != WeaponId.SHOTGUN) {
                soundCache["reload_${w.id}"] = synthWeaponReload(w)
            }
        }
        soundCache["shotgun_shell"] = synthShotgunShellInsert()
        soundCache["shotgun_pump"] = synthShotgunPump()
        soundCache["equip"] = synthEquip()
        soundCache["empty"] = synthClick(1500f, 0.16f)
        soundCache["hm_0_0"] = synthHitmarker(headshot = false, killed = false)
        soundCache["hm_1_0"] = synthHitmarker(headshot = true, killed = false)
        soundCache["hm_0_1"] = synthHitmarker(headshot = false, killed = true)
        soundCache["hm_1_1"] = synthHitmarker(headshot = true, killed = true)
        soundCache["body_0"] = synthBodyImpact(false)
        soundCache["body_1"] = synthBodyImpact(true)
        for (m in MeleeId.entries) {
            soundCache["swing_${m.id}_0"] = synthMeleeSwing(m, false)
            soundCache["swing_${m.id}_1"] = synthMeleeSwing(m, true)
            soundCache["mhit_${m.id}_flesh"] = synthMeleeHit(m, "flesh")
            soundCache["mhit_${m.id}_head"] = synthMeleeHit(m, "head")
            soundCache["mhit_${m.id}_wall"] = synthMeleeHit(m, "wall")
        }
        soundCache["hurt"] = synthHurt()
        soundCache["step_0"] = synthFootstep(false, 0)
        soundCache["step_1"] = synthFootstep(false, 1)
        soundCache["step_sprint_0"] = synthFootstep(true, 0)
        soundCache["step_sprint_1"] = synthFootstep(true, 1)
        soundCache["land"] = synthLand(heavy = false)
        soundCache["land_heavy"] = synthLand(heavy = true)
        soundCache["slide"] = synthSlide()
        soundCache["jump"] = synthJump()
        soundCache["breath_light"] = synthBreath(heavy = false)
        soundCache["breath_heavy"] = synthBreath(heavy = true)
        soundCache["heartbeat"] = synthHeartbeat()
        soundCache["casing"] = synthCasingClink()
        soundCache["crystal_freeze"] = synthCrystalFreeze()
        soundCache["crystal_crack"] = synthCrystalCrack()
        soundCache["crystal"] = synthCrystalShatter()
        soundCache["death"] = synthDeathGroan()
        soundCache["ui"] = synthUiClick()
        soundCache["deploy"] = synthDeploy()
        soundCache["win"] = synthMatchEnd(true)
        soundCache["lose"] = synthMatchEnd(false)
        soundCache["airdrop"] = synthParachuteCue()
        soundCache["crate"] = synthCrateOpen()
        soundCache["loot"] = synthLootPickup()
        soundCache["medkit"] = synthMedkitHeal()
    }

    fun playShot(weapon: WeaponId, volumeScale: Float = 1.0f) {
        val localFlag = if (volumeScale > 0.5f) "1" else "0"
        playBuffer("shot_${weapon.id}_$localFlag", volumeScale)
    }

    fun playBotShot(weapon: WeaponId, distance: Float) {
        val atten = max(0.04f, 1f - distance / 58f)
        if (atten <= 0.04f) return
        playShot(weapon, atten * 0.48f)
    }

    fun playReload(weaponId: WeaponId) {
        if (weaponId == WeaponId.SHOTGUN) {
            playShotgunShellInsert()
            return
        }
        val key = "reload_${weaponId.id}"
        if (!soundCache.containsKey(key)) soundCache[key] = synthWeaponReload(weaponId)
        playBuffer(key, 0.82f)
    }

    fun playShotgunShellInsert() {
        playBuffer("shotgun_shell", 0.82f)
    }

    fun playShotgunPump() {
        playBuffer("shotgun_pump", 0.86f)
    }

    fun playWeaponEquip() = playBuffer("equip", 0.72f)
    fun playEmptyClick() = playBuffer("empty", 0.7f)
    fun playHitmarker(headshot: Boolean, killed: Boolean) =
        playBuffer("hm_${if (headshot) 1 else 0}_${if (killed) 1 else 0}", 0.85f)

    fun playBulletBodyImpact(headshot: Boolean) =
        playBuffer("body_${if (headshot) 1 else 0}", 0.85f)

    fun playMeleeSwing(meleeId: MeleeId, heavy: Boolean) =
        playBuffer("swing_${meleeId.id}_${if (heavy) 1 else 0}", 0.85f)

    fun playMeleeHit(meleeId: MeleeId, hitType: String) =
        playBuffer("mhit_${meleeId.id}_$hitType", 0.85f)

    fun playHurt() = playBuffer("hurt", 0.82f)

    fun playFootstep(sprinting: Boolean) {
        stepParity = 1 - stepParity
        val key = if (sprinting) "step_sprint_$stepParity" else "step_$stepParity"
        playBuffer(key, if (sprinting) 0.56f else 0.38f)
    }

    fun playLandImpact(impactSpeed: Float = 7f) {
        val heavy = impactSpeed > 9.5f
        playBuffer(if (heavy) "land_heavy" else "land", if (heavy) 0.86f else 0.72f)
    }

    fun playSlide() = playBuffer("slide", 0.72f)
    fun playJumpTakeoff() = playBuffer("jump", 0.78f)
    fun playPlayerBreath(heavy: Boolean, volume: Float = 0.52f) =
        playBuffer(if (heavy) "breath_heavy" else "breath_light", volume)
    fun playLowHpHeartbeat(volume: Float = 0.65f) = playBuffer("heartbeat", volume)
    fun playCasingClink() = playBuffer("casing", 0.24f)
    fun playCrystalFreeze() = playBuffer("crystal_freeze", 0.85f)

    fun playCrystalCrack(distance: Float = 0f) {
        val vol = if (distance <= 0f) 0.86f else max(0.08f, (1f - distance / 46f) * 0.82f)
        if (vol <= 0.08f) return
        playBuffer("crystal_crack", vol)
    }

    fun playCrystalShatter(distance: Float = 0f) {
        val vol = if (distance <= 0f) 0.92f else max(0.08f, (1f - distance / 46f) * 0.88f)
        if (vol <= 0.08f) return
        playBuffer("crystal", vol)
    }

    fun playDeathGroan(distance: Float = 0f) {
        val vol = if (distance <= 0f) 0.85f else max(0.06f, (1f - distance / 42f) * 0.72f)
        if (vol <= 0.06f) return
        playBuffer("death", vol)
    }

    fun playUiClick() = playBuffer("ui", 0.55f)
    fun playDeploy() = playBuffer("deploy", 0.75f)
    fun playMatchEnd(victory: Boolean) = playBuffer(if (victory) "win" else "lose", 0.75f)
    fun playParachuteDropCue() = playBuffer("airdrop", 0.7f)
    fun playCrateOpen() = playBuffer("crate", 0.8f)
    fun playLootPickup() = playBuffer("loot", 0.72f)
    fun playMedkitHeal() = playBuffer("medkit", 0.75f)

    // ==================== PROCEDURAL PCM SYNTHESIS ====================

    private fun makeBuf(durSec: Float): FloatArray =
        FloatArray(max(1, (SAMPLE_RATE * durSec).toInt()))

    private fun addTone(
        buf: FloatArray,
        startSec: Float,
        durSec: Float,
        f0: Float,
        f1: Float,
        amp: Float,
        wave: Int = 0 // 0=sine, 1=triangle, 2=saw, 3=square
    ) {
        val startIdx = (startSec * SAMPLE_RATE).toInt().coerceAtLeast(0)
        val len = (durSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val endIdx = min(buf.size, startIdx + len)
        var phase = 0f
        for (i in startIdx until endIdx) {
            val t = (i - startIdx).toFloat() / len
            val freq = f0 * (f1 / max(1f, f0)).pow(t)
            phase += freq / SAMPLE_RATE
            val p = phase - phase.toInt()
            val sample = when (wave) {
                1 -> 1f - 4f * kotlin.math.abs(p - 0.5f)
                2 -> 2f * p - 1f
                3 -> if (p < 0.5f) 1f else -1f
                else -> sin(p * 2f * PI.toFloat())
            }
            val env = exp(-5.2f * t)
            buf[i] += sample * amp * env
        }
    }

    private fun addFilteredNoise(
        buf: FloatArray,
        startSec: Float,
        durSec: Float,
        cutoff0: Float,
        cutoff1: Float,
        amp: Float,
        highpass: Boolean = false,
        decayRate: Float = 4.8f,
        attackFrac: Float = 0.04f
    ) {
        val startIdx = (startSec * SAMPLE_RATE).toInt().coerceAtLeast(0)
        val len = (durSec * SAMPLE_RATE).toInt().coerceAtLeast(1)
        val endIdx = min(buf.size, startIdx + len)
        var lp = 0f
        var prevIn = 0f
        var hp = 0f
        for (i in startIdx until endIdx) {
            val t = (i - startIdx).toFloat() / len
            val white = rng.nextFloat() * 2f - 1f
            val fc = cutoff0 * (cutoff1 / max(20f, cutoff0)).pow(t)
            val rc = 1f / (2f * PI.toFloat() * fc)
            val dt = 1f / SAMPLE_RATE
            val alpha = dt / (rc + dt)
            val filtered = if (highpass) {
                hp = (1f - alpha) * (hp + white - prevIn)
                prevIn = white
                hp
            } else {
                lp += alpha * (white - lp)
                lp
            }
            val attack = if (attackFrac > 0f && t < attackFrac) t / attackFrac else 1f
            val env = attack * exp(-decayRate * max(0f, t - attackFrac))
            buf[i] += filtered * amp * env
        }
    }

    private fun synthShot(w: WeaponId, isLocal: Boolean): FloatArray {
        val dur = when (w) {
            WeaponId.AWP -> 0.72f
            WeaponId.SHOTGUN -> 0.56f
            else -> 0.30f
        }
        val buf = makeBuf(dur)
        when (w) {
            WeaponId.M4A1 -> {
                addTone(buf, 0f, 0.12f, 185f, 44f, 0.62f, 1)
                addFilteredNoise(buf, 0f, 0.18f, 2200f, 380f, 0.72f, decayRate = 5.4f)
                addFilteredNoise(buf, 0.04f, 0.24f, 900f, 240f, 0.24f, decayRate = 3.2f) // echo tail
                addTone(buf, 0.014f, 0.03f, 960f, 260f, 0.18f, 3)
            }
            WeaponId.AK47 -> {
                addTone(buf, 0f, 0.16f, 165f, 36f, 0.76f, 2)
                addFilteredNoise(buf, 0f, 0.21f, 1480f, 300f, 0.80f, decayRate = 4.6f)
                addFilteredNoise(buf, 0.05f, 0.24f, 820f, 210f, 0.26f, decayRate = 3.0f)
                addTone(buf, 0.02f, 0.036f, 720f, 310f, 0.18f, 3)
            }
            WeaponId.AK47_MYTHIC -> {
                addTone(buf, 0f, 0.18f, 175f, 32f, 0.78f, 2)
                addTone(buf, 0f, 0.14f, 1950f, 460f, 0.30f, 1)
                addTone(buf, 0.01f, 0.20f, 2640f, 1480f, 0.16f, 0)
                addFilteredNoise(buf, 0f, 0.22f, 1850f, 360f, 0.78f)
            }
            WeaponId.SHOTGUN -> {
                addTone(buf, 0f, 0.30f, 130f, 24f, 0.96f, 0)
                addFilteredNoise(buf, 0f, 0.42f, 3400f, 220f, 0.96f, decayRate = 3.6f)
                if (isLocal) {
                    addTone(buf, 0.32f, 0.045f, 640f, 270f, 0.24f, 3)
                    addTone(buf, 0.43f, 0.045f, 910f, 390f, 0.26f, 3)
                }
            }
            WeaponId.DEAGLE -> {
                addTone(buf, 0f, 0.19f, 255f, 40f, 0.84f, 1)
                addFilteredNoise(buf, 0f, 0.26f, 2800f, 440f, 0.88f)
                addTone(buf, 0.024f, 0.038f, 1520f, 620f, 0.22f, 3)
            }
            WeaponId.AWP -> {
                addTone(buf, 0f, 0.38f, 145f, 26f, 0.96f, 0)
                addFilteredNoise(buf, 0f, 0.65f, 4200f, 240f, 0.92f, decayRate = 3.2f)
                if (isLocal) {
                    addTone(buf, 0.36f, 0.045f, 1140f, 480f, 0.20f, 3)
                    addTone(buf, 0.49f, 0.045f, 840f, 350f, 0.22f, 3)
                }
            }
            WeaponId.P90 -> {
                addTone(buf, 0f, 0.06f, 290f, 86f, 0.42f, 1)
                addFilteredNoise(buf, 0f, 0.09f, 3100f, 880f, 0.50f)
            }
            WeaponId.MP5 -> {
                addTone(buf, 0f, 0.075f, 235f, 72f, 0.46f, 1)
                addFilteredNoise(buf, 0f, 0.10f, 2500f, 680f, 0.50f)
            }
        }
        return buf
    }

    private fun synthClick(freq: Float, amp: Float): FloatArray {
        val buf = makeBuf(0.05f)
        addTone(buf, 0f, 0.045f, freq, freq * 0.45f, amp, 3)
        return buf
    }

    private fun synthWeaponReload(weapon: WeaponId): FloatArray {
        val dur = com.example.model.GameConstants.WEAPONS.getValue(weapon).reloadTime
        val buf = makeBuf(dur)
        when (weapon) {
            WeaponId.M4A1 -> {
                // Polymer mag catch release + smooth upward seat + AR T-handle rack & bolt catch snap
                addTone(buf, dur * 0.14f, 0.035f, 920f, 410f, 0.25f, 3)
                addFilteredNoise(buf, dur * 0.16f, 0.16f, 1600f, 700f, 0.24f)
                addTone(buf, dur * 0.56f, 0.045f, 460f, 210f, 0.34f, 3)
                addFilteredNoise(buf, dur * 0.57f, 0.09f, 1100f, 480f, 0.22f)
                addTone(buf, dur * 0.63f, 0.035f, 1180f, 560f, 0.26f, 3)
                addFilteredNoise(buf, dur * 0.74f, 0.11f, 2200f, 1300f, 0.26f, highpass = true)
                addTone(buf, dur * 0.77f, 0.040f, 1080f, 520f, 0.25f, 3)
                addTone(buf, dur * 0.86f, 0.045f, 1480f, 640f, 0.34f, 3)
            }
            WeaponId.AK47 -> {
                // Steel paddle release + rock-out scrape + chunky steel mag rock-in + heavy right-side bolt cycle
                addTone(buf, dur * 0.13f, 0.040f, 740f, 310f, 0.28f, 3)
                addFilteredNoise(buf, dur * 0.16f, 0.18f, 1250f, 460f, 0.28f)
                addTone(buf, dur * 0.50f, 0.045f, 620f, 280f, 0.24f, 3)
                addTone(buf, dur * 0.58f, 0.055f, 310f, 130f, 0.42f, 2)
                addFilteredNoise(buf, dur * 0.58f, 0.10f, 950f, 350f, 0.28f)
                addFilteredNoise(buf, dur * 0.74f, 0.13f, 1900f, 950f, 0.32f, highpass = true)
                addTone(buf, dur * 0.76f, 0.045f, 890f, 390f, 0.28f, 3)
                addTone(buf, dur * 0.85f, 0.050f, 1220f, 490f, 0.36f, 3)
            }
            WeaponId.AK47_MYTHIC -> {
                // Crystalline harmonic release + plasma conduit hum + crystal mag lock chime + radiant bolt charge
                addTone(buf, dur * 0.12f, 0.09f, 1760f, 880f, 0.22f, 0)
                addFilteredNoise(buf, dur * 0.15f, 0.20f, 2400f, 900f, 0.22f, highpass = true)
                addTone(buf, dur * 0.54f, 0.16f, 660f, 1320f, 0.24f, 1)
                addTone(buf, dur * 0.58f, 0.18f, 2217f, 2640f, 0.18f, 0)
                addTone(buf, dur * 0.59f, 0.05f, 320f, 140f, 0.34f, 2)
                addFilteredNoise(buf, dur * 0.74f, 0.14f, 3200f, 1600f, 0.26f, highpass = true)
                addTone(buf, dur * 0.83f, 0.20f, 1480f, 2960f, 0.20f, 0)
                addTone(buf, dur * 0.85f, 0.05f, 1320f, 540f, 0.30f, 3)
            }
            WeaponId.MP5 -> {
                // Curved steel mag release + crisp mag seat + punchy HK slap on forward cocking tube
                addTone(buf, dur * 0.14f, 0.035f, 880f, 390f, 0.24f, 3)
                addFilteredNoise(buf, dur * 0.16f, 0.14f, 1700f, 750f, 0.22f)
                addTone(buf, dur * 0.55f, 0.045f, 440f, 210f, 0.32f, 3)
                addTone(buf, dur * 0.61f, 0.035f, 1040f, 510f, 0.24f, 3)
                // HK Slap: palm thump + bright hollow steel cocking spring snap
                addTone(buf, dur * 0.77f, 0.055f, 260f, 95f, 0.42f, 1)
                addFilteredNoise(buf, dur * 0.77f, 0.08f, 2600f, 1100f, 0.36f)
                addTone(buf, dur * 0.81f, 0.045f, 1680f, 760f, 0.36f, 3)
            }
            WeaponId.P90 -> {
                // Top-latch pinch + long top-feedwell slide out + crisp downward top-mag snap + compact bolt charge
                addTone(buf, dur * 0.12f, 0.035f, 1280f, 640f, 0.22f, 3)
                addFilteredNoise(buf, dur * 0.15f, 0.24f, 2100f, 1150f, 0.22f)
                addFilteredNoise(buf, dur * 0.48f, 0.18f, 1350f, 2200f, 0.20f)
                addTone(buf, dur * 0.62f, 0.045f, 520f, 230f, 0.34f, 3)
                addTone(buf, dur * 0.66f, 0.035f, 1460f, 720f, 0.28f, 3)
                addFilteredNoise(buf, dur * 0.78f, 0.10f, 2000f, 1200f, 0.22f, highpass = true)
                addTone(buf, dur * 0.85f, 0.040f, 1350f, 610f, 0.30f, 3)
            }
            WeaponId.DEAGLE -> {
                // Crisp sidearm release + hollow mag slide + fast grip slap + heavy steel slide release clack
                addTone(buf, dur * 0.13f, 0.03f, 1320f, 620f, 0.24f, 3)
                addFilteredNoise(buf, dur * 0.15f, 0.12f, 2400f, 1200f, 0.20f, highpass = true)
                addTone(buf, dur * 0.56f, 0.04f, 540f, 240f, 0.34f, 3)
                addTone(buf, dur * 0.61f, 0.03f, 1520f, 780f, 0.26f, 3)
                addTone(buf, dur * 0.77f, 0.04f, 1180f, 520f, 0.28f, 3)
                addTone(buf, dur * 0.85f, 0.045f, 1740f, 760f, 0.38f, 3)
                addFilteredNoise(buf, dur * 0.85f, 0.07f, 2800f, 1400f, 0.26f)
            }
            WeaponId.AWP -> {
                // Heavy box mag release + weighty metal insert lock + precision 3-beat bolt action cycle
                addTone(buf, dur * 0.12f, 0.045f, 620f, 260f, 0.30f, 3)
                addFilteredNoise(buf, dur * 0.15f, 0.20f, 1100f, 420f, 0.26f)
                addTone(buf, dur * 0.54f, 0.060f, 260f, 110f, 0.44f, 2)
                addTone(buf, dur * 0.58f, 0.040f, 940f, 440f, 0.28f, 3)
                // Bolt lift + pull + push-lock
                addTone(buf, dur * 0.72f, 0.038f, 1240f, 560f, 0.28f, 3)
                addFilteredNoise(buf, dur * 0.76f, 0.11f, 1850f, 900f, 0.26f, highpass = true)
                addTone(buf, dur * 0.84f, 0.045f, 880f, 370f, 0.30f, 3)
                addTone(buf, dur * 0.90f, 0.045f, 1120f, 480f, 0.34f, 3)
            }
            WeaponId.SHOTGUN -> return synthShotgunShellInsert()
        }
        return buf
    }

    private fun synthShotgunShellInsert(): FloatArray {
        val buf = makeBuf(0.32f)
        // Lifter gate metallic click + heavy 12ga hull thump into tubular mag + spring follower catch
        addTone(buf, 0.02f, 0.032f, 1240f, 540f, 0.28f, 3)
        addTone(buf, 0.09f, 0.085f, 235f, 82f, 0.46f, 1)
        addFilteredNoise(buf, 0.08f, 0.11f, 1450f, 520f, 0.30f)
        addTone(buf, 0.20f, 0.035f, 1520f, 680f, 0.30f, 3)
        return buf
    }

    private fun synthShotgunPump(): FloatArray {
        val buf = makeBuf(0.38f)
        // Double-stroke ribbed forend rack: pull back ratchet + solid forward chamber lock
        addFilteredNoise(buf, 0.02f, 0.12f, 1800f, 880f, 0.30f, highpass = true)
        addTone(buf, 0.04f, 0.045f, 680f, 290f, 0.34f, 3)
        addFilteredNoise(buf, 0.18f, 0.13f, 2100f, 750f, 0.34f)
        addTone(buf, 0.20f, 0.055f, 960f, 380f, 0.42f, 3)
        addTone(buf, 0.22f, 0.090f, 220f, 75f, 0.36f, 1)
        return buf
    }

    private fun synthEquip(): FloatArray {
        val buf = makeBuf(0.36f)
        addFilteredNoise(buf, 0f, 0.20f, 900f, 420f, 0.22f)
        addTone(buf, 0.18f, 0.04f, 960f, 430f, 0.22f, 3)
        addTone(buf, 0.29f, 0.04f, 1320f, 590f, 0.26f, 3)
        return buf
    }

    private fun synthHitmarker(headshot: Boolean, killed: Boolean): FloatArray {
        val buf = makeBuf(0.24f)
        addTone(buf, 0f, 0.055f, if (headshot) 2100f else 1450f, if (headshot) 1100f else 720f, 0.36f, 0)
        if (headshot) addTone(buf, 0f, 0.14f, 2900f, 2400f, 0.26f, 1)
        if (killed) addTone(buf, 0.02f, 0.18f, 160f, 55f, 0.42f, 0)
        return buf
    }

    private fun synthBodyImpact(headshot: Boolean): FloatArray {
        val buf = makeBuf(0.12f)
        addTone(buf, 0f, 0.085f, if (headshot) 195f else 148f, 42f, 0.64f, 1)
        addFilteredNoise(buf, 0f, 0.095f, if (headshot) 1350f else 880f, 240f, 0.74f)
        if (headshot) addFilteredNoise(buf, 0f, 0.085f, 2750f, 1900f, 0.62f, highpass = true)
        return buf
    }

    private fun synthMeleeSwing(m: MeleeId, heavy: Boolean): FloatArray {
        val dur = if (heavy) 0.26f else 0.19f
        val buf = makeBuf(dur)
        val f0 = when (m) {
            MeleeId.WRENCH -> if (heavy) 520f else 680f
            MeleeId.KATANA -> if (heavy) 1850f else 2300f
            MeleeId.KNIFE -> if (heavy) 1600f else 2100f
        }
        val f1 = when (m) {
            MeleeId.WRENCH -> 170f
            MeleeId.KATANA -> 520f
            MeleeId.KNIFE -> 640f
        }
        addFilteredNoise(buf, 0f, dur, f0, f1, if (heavy) 0.58f else 0.42f)
        return buf
    }

    private fun synthMeleeHit(m: MeleeId, hitType: String): FloatArray {
        val buf = makeBuf(0.22f)
        if (hitType == "wall") {
            val freq = when (m) {
                MeleeId.WRENCH -> 460f
                MeleeId.KATANA -> 1780f
                MeleeId.KNIFE -> 1420f
            }
            addTone(buf, 0f, 0.045f, freq, freq * 0.45f, 0.36f, 3)
            addTone(buf, 0.015f, 0.045f, freq * 1.45f, freq * 0.65f, 0.22f, 3)
            return buf
        }
        addTone(buf, 0f, if (m == MeleeId.WRENCH) 0.18f else 0.11f, if (m == MeleeId.WRENCH) 140f else 185f, 34f, 0.80f, 1)
        addFilteredNoise(buf, 0f, 0.13f, if (m == MeleeId.WRENCH) 680f else 2100f, if (m == MeleeId.WRENCH) 190f else 580f, 0.72f)
        if (hitType == "head" || m == MeleeId.WRENCH) {
            addTone(buf, 0f, 0.04f, if (hitType == "head") 1950f else 620f, 320f, 0.28f, 3)
        }
        return buf
    }

    private fun synthHurt(): FloatArray {
        val buf = makeBuf(0.18f)
        addTone(buf, 0f, 0.14f, 165f, 75f, 0.34f, 1)
        addFilteredNoise(buf, 0f, 0.16f, 720f, 240f, 0.52f)
        return buf
    }

    private fun synthFootstep(sprinting: Boolean, parity: Int): FloatArray {
        val buf = makeBuf(0.12f)
        // Boot sole thud + grit crunch + subtle vest rustle
        addTone(buf, 0f, 0.065f, if (parity == 0) 98f else 88f, 38f, if (sprinting) 0.34f else 0.20f, 0)
        addFilteredNoise(buf, 0f, 0.09f, if (parity == 0) 560f else 480f, 180f, if (sprinting) 0.36f else 0.22f)
        if (sprinting) {
            addFilteredNoise(buf, 0.02f, 0.08f, 1600f, 900f, 0.14f, highpass = true)
        }
        return buf
    }

    private fun synthLand(heavy: Boolean): FloatArray {
        val buf = makeBuf(if (heavy) 0.28f else 0.21f)
        // Heavy double boot impact + body compression + tactical gear rattle
        addTone(buf, 0f, 0.19f, if (heavy) 115f else 98f, 30f, if (heavy) 0.62f else 0.44f, 0)
        addTone(buf, 0.028f, 0.12f, 82f, 28f, if (heavy) 0.40f else 0.26f, 1)
        addFilteredNoise(buf, 0f, 0.17f, 640f, 160f, if (heavy) 0.48f else 0.34f)
        addFilteredNoise(buf, 0.015f, 0.14f, 1550f, 820f, if (heavy) 0.22f else 0.14f, highpass = true)
        if (heavy) {
            // Sharp exertion grunt on hard landing
            addTone(buf, 0.01f, 0.15f, 145f, 88f, 0.26f, 2)
        }
        return buf
    }

    private fun synthSlide(): FloatArray {
        val buf = makeBuf(0.56f)
        addTone(buf, 0f, 0.14f, 130f, 52f, 0.28f, 0)
        addFilteredNoise(buf, 0f, 0.52f, 1650f, 340f, 0.44f, decayRate = 3.2f, attackFrac = 0.06f)
        addFilteredNoise(buf, 0.02f, 0.42f, 2600f, 1150f, 0.20f, highpass = true, decayRate = 3.6f)
        return buf
    }

    private fun synthJump(): FloatArray {
        val buf = makeBuf(0.22f)
        // Explosive boot push-off + cloth snap + crisp upward exhale/effort cue
        addTone(buf, 0f, 0.10f, 138f, 64f, 0.36f, 0)
        addTone(buf, 0.02f, 0.13f, 158f, 118f, 0.18f, 1)
        addFilteredNoise(buf, 0f, 0.16f, 580f, 1850f, 0.28f, decayRate = 4.2f)
        addFilteredNoise(buf, 0.03f, 0.15f, 920f, 620f, 0.20f, attackFrac = 0.15f)
        return buf
    }

    private fun synthBreath(heavy: Boolean): FloatArray {
        // Dual-phase inhale + exhale vocal-tract filtered air rush
        val dur = if (heavy) 0.72f else 0.58f
        val buf = makeBuf(dur)
        val inDur = if (heavy) 0.25f else 0.20f
        val exStart = inDur + 0.04f
        val exDur = dur - exStart
        // Inhale: soft rising airway sound
        addFilteredNoise(buf, 0f, inDur, 480f, 920f, if (heavy) 0.34f else 0.20f, decayRate = 2.0f, attackFrac = 0.32f)
        // Exhale: warmer descending chest/mouth breath
        addFilteredNoise(buf, exStart, exDur, if (heavy) 840f else 680f, 310f, if (heavy) 0.42f else 0.25f, decayRate = 2.6f, attackFrac = 0.18f)
        if (heavy) {
            // Subtle vocal cord sigh formant
            addTone(buf, exStart + 0.02f, exDur * 0.7f, 155f, 115f, 0.09f, 1)
        }
        return buf
    }

    private fun synthHeartbeat(): FloatArray {
        val buf = makeBuf(0.46f)
        // Lub-dub muffled sub-bass cardiac pulse
        addTone(buf, 0f, 0.13f, 64f, 36f, 0.52f, 0)
        addTone(buf, 0.18f, 0.15f, 54f, 32f, 0.40f, 0)
        return buf
    }

    private fun synthCasingClink(): FloatArray {
        val buf = makeBuf(0.11f)
        addTone(buf, 0f, 0.06f, 4280f, 3920f, 0.22f, 0)
        addTone(buf, 0.038f, 0.05f, 4720f, 4450f, 0.14f, 0)
        return buf
    }

    private fun synthCrystalFreeze(): FloatArray {
        val buf = makeBuf(0.38f)
        addTone(buf, 0f, 0.20f, 220f, 64f, 0.36f, 0)
        addTone(buf, 0f, 0.24f, 1760f, 2637.02f, 0.20f, 0)
        addTone(buf, 0.03f, 0.26f, 2637.02f, 3520f, 0.16f, 1)
        addTone(buf, 0.07f, 0.25f, 3520f, 4698.63f, 0.14f, 0)
        addFilteredNoise(buf, 0f, 0.30f, 3800f, 5200f, 0.22f, highpass = true, decayRate = 4.2f)
        return buf
    }

    private fun synthCrystalCrack(): FloatArray {
        val buf = makeBuf(0.45f)
        val snapTimes = floatArrayOf(0.0f, 0.10f, 0.20f, 0.30f, 0.38f)
        snapTimes.forEachIndexed { idx, t ->
            val f = 1480f + idx * 340f
            addTone(buf, t, 0.055f, f, f * 0.42f, 0.26f + idx * 0.03f, 3)
            addFilteredNoise(buf, t, 0.075f, 3200f, 1400f, 0.24f + idx * 0.03f, highpass = true)
        }
        // Rising inner-light harmonic charge
        addTone(buf, 0.04f, 0.40f, 440f, 1320f, 0.18f, 1)
        addTone(buf, 0.08f, 0.36f, 880f, 2217.46f, 0.16f, 0)
        return buf
    }

    private fun synthCrystalShatter(): FloatArray {
        val buf = makeBuf(0.58f)
        addTone(buf, 0f, 0.26f, 195f, 38f, 0.50f, 0)
        val chimes = floatArrayOf(2217.46f, 2793.83f, 3322.44f, 3951.07f, 4434.92f, 5274.04f)
        chimes.forEachIndexed { idx, freq ->
            addTone(buf, idx * 0.022f, 0.30f, freq, freq * 0.88f, 0.22f, 1)
        }
        // Cascading crystal floor scatter tinkles
        val tinkles = floatArrayOf(3135.96f, 4186.01f, 3729.31f, 4698.63f)
        tinkles.forEachIndexed { idx, freq ->
            addTone(buf, 0.18f + idx * 0.075f, 0.14f, freq, freq * 0.94f, 0.11f, 0)
        }
        addFilteredNoise(buf, 0f, 0.44f, 3200f, 1600f, 0.32f, highpass = true)
        return buf
    }

    private fun synthDeathGroan(): FloatArray {
        val buf = makeBuf(0.62f)
        addTone(buf, 0f, 0.54f, 145f, 80f, 0.42f, 2)
        addFilteredNoise(buf, 0f, 0.56f, 920f, 420f, 0.22f)
        addTone(buf, 0.34f, 0.20f, 88f, 30f, 0.52f, 0)
        return buf
    }

    private fun synthUiClick(): FloatArray {
        val buf = makeBuf(0.045f)
        addTone(buf, 0f, 0.04f, 980f, 520f, 0.16f, 0)
        return buf
    }

    private fun synthDeploy(): FloatArray {
        val buf = makeBuf(0.42f)
        floatArrayOf(220f, 330f, 440f).forEachIndexed { idx, f ->
            addTone(buf, idx * 0.07f, 0.25f, f, f, 0.20f, 1)
        }
        return buf
    }

    private fun synthMatchEnd(victory: Boolean): FloatArray {
        val buf = makeBuf(0.95f)
        val notes = if (victory) floatArrayOf(392f, 493.88f, 587.33f, 783.99f) else floatArrayOf(330f, 293.66f, 246.94f, 196f)
        notes.forEachIndexed { idx, f ->
            addTone(buf, idx * 0.13f, 0.44f, f, f, 0.18f, 1)
        }
        return buf
    }

    private fun synthParachuteCue(): FloatArray {
        val buf = makeBuf(0.35f)
        addTone(buf, 0f, 0.18f, 660f, 660f, 0.18f, 0)
        addTone(buf, 0.11f, 0.18f, 880f, 880f, 0.18f, 0)
        return buf
    }

    private fun synthCrateOpen(): FloatArray {
        val buf = makeBuf(0.45f)
        addTone(buf, 0f, 0.04f, 780f, 360f, 0.28f, 3)
        addTone(buf, 0.08f, 0.04f, 1020f, 460f, 0.26f, 3)
        addFilteredNoise(buf, 0.06f, 0.35f, 550f, 1600f, 0.26f)
        return buf
    }

    private fun synthLootPickup(): FloatArray {
        val buf = makeBuf(0.16f)
        addTone(buf, 0f, 0.04f, 1180f, 520f, 0.20f, 3)
        addTone(buf, 0.02f, 0.12f, 520f, 980f, 0.18f, 1)
        return buf
    }

    private fun synthMedkitHeal(): FloatArray {
        val buf = makeBuf(0.95f)
        addFilteredNoise(buf, 0f, 0.55f, 1800f, 1400f, 0.16f, highpass = true)
        floatArrayOf(440f, 554.37f, 659.25f).forEachIndexed { idx, f ->
            addTone(buf, 0.25f + idx * 0.12f, 0.35f, f, f, 0.18f, 0)
        }
        return buf
    }
}
