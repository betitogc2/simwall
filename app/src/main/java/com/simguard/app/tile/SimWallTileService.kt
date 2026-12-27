package com.simguard.app.tile

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.simguard.app.R
import com.simguard.app.SimGuardApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android Quick Settings Tile for 1-tap temporary 1-hour pause / resume of SimWall.
 */
class SimWallTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? SimGuardApp ?: return
        val repo = app.repository
        if (repo.isProtectionActive()) {
            repo.pauseForMinutes(DEFAULT_TILE_PAUSE_MINUTES)
        } else {
            repo.resumeNow()
        }
        refreshTileState()
    }

    private fun refreshTileState() {
        val tile = qsTile ?: return
        val app = application as? SimGuardApp ?: return
        val repo = app.repository
        val nowMs = System.currentTimeMillis()

        val active = repo.isProtectionActive(nowMs)
        val pausedTemporarily = repo.isTemporarilyPaused(nowMs)

        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                active -> getString(R.string.tile_active)
                pausedTemporarily -> {
                    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                    getString(R.string.tile_paused_until, fmt.format(Date(repo.pausedUntilMs.value)))
                }
                else -> getString(R.string.tile_paused)
            }
        }
        tile.updateTile()
    }

    companion object {
        const val DEFAULT_TILE_PAUSE_MINUTES = 60

        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, SimWallTileService::class.java)
                )
            }
        }
    }
}
