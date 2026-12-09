package com.llmandroid.chat

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class DeviceStats(
    val usedRamBytes: Long = 0,
    val totalRamBytes: Long = 0,
    val batteryTempC: Float? = null,
)

object DeviceMonitor {
    fun read(context: Context): DeviceStats {
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE }?.div(10f)
        return DeviceStats(mi.totalMem - mi.availMem, mi.totalMem, temp)
    }

    fun flow(context: Context, periodMs: Long = 2000): Flow<DeviceStats> = flow {
        while (true) {
            emit(read(context))
            delay(periodMs)
        }
    }.flowOn(Dispatchers.Default)
}
