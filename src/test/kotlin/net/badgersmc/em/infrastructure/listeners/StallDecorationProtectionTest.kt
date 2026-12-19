package net.badgersmc.em.infrastructure.listeners

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.papermc.paper.event.player.PlayerOpenSignEvent
import net.badgersmc.em.domain.ports.GuildProvider
import net.badgersmc.em.domain.stall.Stall
import net.badgersmc.em.domain.stall.OwnerRef
import org.bukkit.Location
import org.bukkit.block.BlockFace
import org.bukkit.entity.GlowItemFrame
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class StallDecorationProtectionTest {
    private val guilds = mockk<GuildProvider>()
    private val regions = mockk<StallAccessRegions>()
    private val stall = mockk<Stall>()
    private val actor = mockk<Player>()
    private val actorId = UUID.randomUUID()
    private val position = Location(null, 10.5, 64.5, 20.5)
    private val support = position.clone().add(0.0, 0.0, -1.0)
    private val listener = StallVisitorProtectionListener(mockk(), guilds, cachedRegions = regions)

    init {
        every { actor.uniqueId } returns actorId
        every { actor.hasPermission("enthusiamarket.admin") } returns false
        every { regions.at(position) } returns listOf(stall)
        every { regions.at(support) } returns listOf(stall)
        every { stall.canManage(actorId, guilds) } returns false
        every { stall.isActiveGuildStall() } returns false
    }

    private fun openSign() = mockk<PlayerOpenSignEvent>(relaxed = true) {
        every { player } returns actor
        every { sign.location } returns position
    }

    private fun changeSign() = mockk<SignChangeEvent>(relaxed = true) {
        every { player } returns actor
        every { block.location } returns position
    }

    @Test fun `sign editor and save enforce the same current stall permission`() {
        val open = openSign()
        val change = changeSign()
        listener.onOpenSign(open)
        listener.onCommitSign(change)
        verify(exactly = 1) { open.isCancelled = true }
        verify(exactly = 1) { change.isCancelled = true }
    }

    @Test fun `authorized player and ordinary signs outside stalls remain unaffected`() {
        every { stall.canManage(actorId, guilds) } returns true
        val staffEdit = changeSign()
        listener.onCommitSign(staffEdit)
        verify(exactly = 0) { staffEdit.isCancelled = any() }

        every { stall.canManage(actorId, guilds) } returns false
        every { regions.at(position) } returns emptyList()
        val outsideEdit = changeSign()
        listener.onCommitSign(outsideEdit)
        verify(exactly = 0) { outsideEdit.isCancelled = any() }
    }

    @Test fun `stock editors keep decorative sign access without gaining shop management`() {
        every { stall.isActiveGuildStall() } returns true
        every { stall.owner } returns OwnerRef.guild("fixture-guild")
        every { guilds.isMember(actorId, "fixture-guild") } returns true
        every { guilds.hasShopPermission(actorId, "fixture-guild", GuildProvider.GuildPermission.EDIT_SHOP_STOCK) } returns true

        val sign = changeSign()
        listener.onCommitSign(sign)
        verify(exactly = 0) { sign.isCancelled = any() }
        verify(exactly = 1) { stall.canManage(actorId, guilds) }
    }

    @Test fun `sign authorization precedes registration and respects existing event denial`() {
        val guard = StallVisitorProtectionListener::class.java.getMethod("onCommitSign", SignChangeEvent::class.java)
            .getAnnotation(EventHandler::class.java)
        val writers = listOf(SignPlaceListener::class.java, PurchaseSignCreateListener::class.java)
        assertEquals(EventPriority.LOWEST, guard.priority)
        assertTrue(guard.ignoreCancelled)
        for (writer in writers) {
            val registration = writer.getMethod("onSignPlace", SignChangeEvent::class.java)
                .getAnnotation(EventHandler::class.java)
            assertTrue(registration.ignoreCancelled)
            assertTrue(registration.priority.ordinal > guard.priority.ordinal)
        }
    }

    @Test fun `frame damage remains denied at a protected supporting block`() {
        every { regions.at(position) } returns emptyList()
        val frame = mockk<ItemFrame> {
            every { location } returns position
            every { attachedFace } returns BlockFace.NORTH
        }
        val event = mockk<EntityDamageByEntityEvent>(relaxed = true) {
            every { entity } returns frame
            every { damageSource.causingEntity } returns actor
        }
        listener.onFrameDamage(event)
        verify(exactly = 1) { event.isCancelled = true }
    }

    @Test fun `frame removal checks the player responsible without changing owner behavior`() {
        val frame = mockk<GlowItemFrame> {
            every { location } returns position
            every { attachedFace } returns BlockFace.NORTH
        }
        val projectile = mockk<Projectile> { every { shooter } returns actor }
        fun event() = mockk<HangingBreakByEntityEvent>(relaxed = true) {
            every { entity } returns frame
            every { damageSource.causingEntity } returns null
            every { remover } returns projectile
        }
        val unauthorized = event()
        listener.onFrameBreak(unauthorized)
        verify(exactly = 1) { unauthorized.isCancelled = true }
        every { stall.canManage(actorId, guilds) } returns true
        val owner = event()
        listener.onFrameBreak(owner)
        verify(exactly = 0) { owner.isCancelled = any() }
    }
}
