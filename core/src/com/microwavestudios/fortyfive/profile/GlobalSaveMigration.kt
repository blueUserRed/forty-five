package com.microwavestudios.fortyfive.profile

import onj.builder.buildOnjObject
import onj.value.OnjObject

object GlobalSaveMigration : MigrationPool() {

    init {
        addMigration(Migration0To1)
    }

    object Migration0To1 : FileMigration(0, 1) {

        override fun migrate(file: OnjObject): OnjObject = buildOnjObject {
            includeAll(file)
            "reduceEffects" with false
        }
    }
}
