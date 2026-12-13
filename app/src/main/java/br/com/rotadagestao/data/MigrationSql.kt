package br.com.rotadagestao.data

/**
 * SQL das migrações do banco (sem dependências do Android, para poder ser conferido em teste
 * contra o esquema gerado pelo Room em app/schemas).
 */
object MigrationSql {
    val V1_TO_V2 = listOf(
        "ALTER TABLE trips ADD COLUMN originUf TEXT",
        "ALTER TABLE trips ADD COLUMN originIbge INTEGER",
        "ALTER TABLE trips ADD COLUMN destinationUf TEXT",
        "ALTER TABLE trips ADD COLUMN destinationIbge INTEGER"
    )

    const val CREATE_TOLLS =
        "CREATE TABLE IF NOT EXISTS `tolls` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tripId` INTEGER NOT NULL, " +
            "`truckId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `amountCents` INTEGER NOT NULL, " +
            "FOREIGN KEY(`tripId`) REFERENCES `trips`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
            "FOREIGN KEY(`truckId`) REFERENCES `trucks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"

    val V2_TO_V3 = listOf(
        CREATE_TOLLS,
        "CREATE INDEX IF NOT EXISTS `index_tolls_tripId` ON `tolls` (`tripId`)",
        "CREATE INDEX IF NOT EXISTS `index_tolls_truckId` ON `tolls` (`truckId`)"
    )
}
