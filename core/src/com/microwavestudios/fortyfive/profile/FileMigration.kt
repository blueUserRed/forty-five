package com.microwavestudios.fortyfive.profile

import onj.value.OnjObject

abstract class FileMigration(val from: Int, val to: Int) {

    abstract fun migrate(file: OnjObject): OnjObject

    class ComboMigration(
        val first: FileMigration,
        val second: FileMigration
    ) : FileMigration(first.from, second.to) {

        init {
            require(first.to == second.from) {
                "Cant construct ComboMigration from mismatching migrations: ${first.to} != ${second.from}"
            }
        }

        override fun migrate(file: OnjObject): OnjObject {
            val inBetween = first.migrate(file)
            return second.migrate(inBetween)
        }
    }

    class IdentityMigration(version: Int) : FileMigration(version, version) {

        override fun migrate(file: OnjObject): OnjObject = file
    }
}

open class MigrationPool {

    val migrators: List<FileMigration>
        field = mutableListOf()

    fun addMigration(migration: FileMigration) {
        migrators.add(migration)
    }

    fun findMigration(from: Int, to: Int): FileMigration? {
        val reachable = mutableListOf<Pair<Int, FileMigration>>()
        reachable.add(from to FileMigration.IdentityMigration(from))

        while (true) {
            if (reachable.isEmpty()) return null
            val cur = reachable.maxBy { it.first }
            reachable.remove(cur)
            migrators.filter { it.from == cur.first }.forEach { migration ->
                val comboMigration = FileMigration.ComboMigration(cur.second, migration)
                if (migration.to == to) return comboMigration
                reachable.add(migration.to to comboMigration)
            }
        }
    }
}
