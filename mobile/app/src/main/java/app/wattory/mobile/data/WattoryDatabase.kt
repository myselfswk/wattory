package app.wattory.mobile.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BatteryDeviceEntity::class,
        BatterySampleEntity::class,
        HealthSnapshotEntity::class,
        BatterySessionEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class WattoryDatabase : RoomDatabase() {
    abstract fun batteryDao(): BatteryDao

    companion object {
        @Volatile
        private var instance: WattoryDatabase? = null

        fun getInstance(context: Context): WattoryDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        WattoryDatabase::class.java,
                        "wattory.db",
                    ).build()
                    .also { instance = it }
            }
    }
}
