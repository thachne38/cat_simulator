package com.zendastudio.animalsimulator

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

/**
 * Cozy Audio Engine: manages gentle looping acoustic background music & low-latency sound effects
 * with persistent user toggles and safe lifecycle handling.
 */
object SoundManager {
    private const val PREFS_NAME = "cat_home_audio"
    private const val KEY_MUSIC = "music_enabled"
    private const val KEY_SFX = "sfx_enabled"

    private var appContext: Context? = null
    private var bgmPlayer: MediaPlayer? = null
    private var soundPool: SoundPool? = null

    private var sfxMeow = 0
    private var sfxMeowKitten = 0
    private var sfxMeowHappy = 0
    private var sfxPurr = 0
    private var sfxPop = 0
    private var sfxCoin = 0
    private var sfxWater = 0
    private var sfxHarvest = 0
    private var sfxCamera = 0

    var musicEnabled: Boolean = true
        private set
    var sfxEnabled: Boolean = true
        private set

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        musicEnabled = prefs.getBoolean(KEY_MUSIC, true)
        sfxEnabled = prefs.getBoolean(KEY_SFX, true)

        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            soundPool = SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(attrs)
                .build().also { pool ->
                    sfxMeow = pool.load(ctx, R.raw.sfx_meow, 1)
                    sfxMeowKitten = pool.load(ctx, R.raw.sfx_meow_kitten, 1)
                    sfxMeowHappy = pool.load(ctx, R.raw.sfx_meow_happy, 1)
                    sfxPurr = pool.load(ctx, R.raw.sfx_purr, 1)
                    sfxPop = pool.load(ctx, R.raw.sfx_pop, 1)
                    sfxCoin = pool.load(ctx, R.raw.sfx_coin, 1)
                    sfxWater = pool.load(ctx, R.raw.sfx_water, 1)
                    sfxHarvest = pool.load(ctx, R.raw.sfx_harvest, 1)
                    sfxCamera = pool.load(ctx, R.raw.sfx_camera, 1)
                }
        }
    }

    fun setMusicEnabled(enabled: Boolean) {
        musicEnabled = enabled
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_MUSIC, enabled)?.apply()
        if (enabled) startBgm() else pauseBgm()
    }

    fun setSfxEnabled(enabled: Boolean) {
        sfxEnabled = enabled
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(KEY_SFX, enabled)?.apply()
    }

    fun startBgm() {
        val ctx = appContext ?: return
        if (!musicEnabled) return
        runCatching {
            val existing = bgmPlayer
            if (existing == null) {
                bgmPlayer = MediaPlayer.create(ctx, R.raw.bgm_cozy)?.apply {
                    isLooping = true
                    setVolume(0.28f, 0.28f)
                    start()
                }
            } else if (!existing.isPlaying) {
                existing.start()
            }
        }
    }

    fun pauseBgm() {
        runCatching {
            bgmPlayer?.let { if (it.isPlaying) it.pause() }
        }
    }

    private fun play(id: Int, volume: Float = 0.65f, rate: Float = 1f) {
        if (!sfxEnabled || id == 0) return
        runCatching { soundPool?.play(id, volume, volume, 1, 0, rate) }
    }

    fun playMeow(pitch: Float = 1.0f) {
        val id = when {
            pitch >= 1.15f && sfxMeowKitten != 0 -> sfxMeowKitten
            sfxMeow != 0 -> sfxMeow
            else -> sfxMeowKitten
        }
        play(id, 0.85f, if (pitch >= 1.15f) 1.0f else pitch.coerceIn(0.88f, 1.15f))
    }
    fun playHappyChirp() = play(if (sfxMeowHappy != 0) sfxMeowHappy else sfxMeow, 0.85f, 1f)
    fun playPurr() = play(sfxPurr, 0.82f, 1f)
    fun playPop() = play(sfxPop, 0.48f, 1f)
    fun playCoin() = play(sfxCoin, 0.65f, 1f)
    fun playWater() = play(sfxWater, 0.62f, 1f)
    fun playHarvest() = play(sfxHarvest, 0.65f, 1f)
    fun playCamera() = play(sfxCamera, 0.75f, 1f)
}
