package net.badgersmc.em

import com.zaxxer.hikari.HikariDataSource
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.unmockkConstructor
import io.mockk.unmockkObject
import io.mockk.verify
import net.badgersmc.em.config.EnthusiaMarketConfig
import net.badgersmc.nexus.persistence.DatabaseFactory
import net.badgersmc.nexus.persistence.DatabaseSpec
import net.badgersmc.nexus.persistence.MigrationRunner
import org.mockbukkit.mockbukkit.MockBukkit
import java.lang.reflect.InvocationTargetException
import java.sql.SQLException
import javax.sql.DataSource
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class MarketDataSourceLifecycleTest {
    private val pool = mockk<HikariDataSource>(relaxed = true)
    private lateinit var plugin: MarketDataSourceLifecycleHarness

    @BeforeTest
    fun setUp() {
        MockBukkit.mock()
        plugin = MockBukkit.loadSimple(MarketDataSourceLifecycleHarness::class.java)
        mockkObject(DatabaseFactory)
        every { DatabaseFactory.open(any<DatabaseSpec.Sqlite>()) } returns pool
        mockkConstructor(MigrationRunner::class)
        every { anyConstructed<MigrationRunner>().runAll() } returns emptyList()
    }

    @AfterTest
    fun tearDown() {
        try {
            MockBukkit.unmock()
        } finally {
            unmockkConstructor(MigrationRunner::class)
            unmockkObject(DatabaseFactory)
        }
    }

    @Test
    fun `disabling the plugin closes the initialized pool`() {
        assertSame(pool, openConfiguredPool())

        plugin.server.pluginManager.disablePlugin(plugin)

        verify(exactly = 1) { pool.close() }
    }

    @Test
    fun `failed startup migration closes its pool before returning the error`() {
        val failure = SQLException("Simulated migration failure in the test pool")
        every { anyConstructed<MigrationRunner>().runAll() } throws failure

        val thrown = assertFailsWith<InvocationTargetException> { openConfiguredPool() }

        assertSame(failure, thrown.cause)
        verify(exactly = 1) { pool.close() }
    }

    // Exercise the real open path without enabling unrelated integrations or starting Paper.
    private fun openConfiguredPool(): DataSource =
        EnthusiaMarket::class.java.getDeclaredMethod("openDataSource", EnthusiaMarketConfig::class.java)
            .apply { isAccessible = true }
            .invoke(plugin, EnthusiaMarketConfig()) as DataSource
}

/** Skip unrelated startup integrations; inherit the production disable callback. */
open class MarketDataSourceLifecycleHarness : EnthusiaMarket() {
    override fun onEnable() = Unit
}