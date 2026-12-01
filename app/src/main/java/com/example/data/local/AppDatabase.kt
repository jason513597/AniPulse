package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun fromStringList(list: List<String>): String = list.joinToString("\n")

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isBlank()) emptyList() else value.split("\n").filter { it.isNotBlank() }
}

@Database(
    entities = [
        BookmarkEntity::class,
        FeedEntity::class,
        ParseHistoryEntity::class,
        WatchRuleEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun feedDao(): FeedDao
    abstract fun parseHistoryDao(): ParseHistoryDao
    abstract fun watchRuleDao(): WatchRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN publishedDate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN seeders INTEGER")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN peers INTEGER")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN filesJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN episodeCurrent INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN episodeTotal INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE feeds ADD COLUMN includeKeywords TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE feeds ADD COLUMN excludeKeywords TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parse_history` (
                        `infoHash` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `magnetUri` TEXT NOT NULL,
                        `totalSizeBytes` INTEGER NOT NULL,
                        `fileCount` INTEGER NOT NULL,
                        `parsedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`infoHash`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_rules` (
                        `id` TEXT NOT NULL,
                        `keyword` TEXT NOT NULL,
                        `preferredSpec` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `lastMatchedTitle` TEXT,
                        `lastMatchedHash` TEXT,
                        `lastCheckedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "magnetpulse.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
