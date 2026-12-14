import java.util.List;
import java.util.Arrays;
import java.util.Objects;
import net.badgersmc.em.application.ItemStackMatch;
import net.badgersmc.em.application.ItemStackSerializer;
import net.badgersmc.em.application.InventoryTransfersKt;
import io.papermc.paper.datacomponent.DataComponentTypes;
import kotlin.jvm.functions.Function1;
import org.bukkit.*;
import org.bukkit.block.Barrel;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionType;
import net.kyori.adventure.text.Component;

public final class MarketStockAcceptance extends JavaPlugin {
    @Override public void onEnable() {
        try {
            var world = Bukkit.getWorlds().getFirst();
            var block = world.getSpawnLocation().clone().add(2, 3, 0).getBlock();
            block.setType(Material.BARREL, false);
            Inventory inventory = ((Barrel) block.getState(false)).getInventory();
            ItemStack speed = potion(PotionType.SWIFTNESS);
            ItemStack heal = potion(PotionType.HEALING);
            ItemStack tinted = speed.clone();
            tinted.editMeta(PotionMeta.class, meta -> meta.setColor(Color.RED));
            ItemStack shellEmpty = item("shulker_box[minecraft:custom_data={}]");
            ItemStack shellMarked = item("shulker_box[minecraft:custom_data={verification:1}]");
            ItemStack potionEmpty = appendData(speed, "potion[minecraft:custom_data={}]");
            ItemStack potionMarked = appendData(speed, "potion[minecraft:custom_data={verification:1}]");
            ItemStack original = box(new ItemStack(Material.SHULKER_BOX), 0, speed, 1, heal);
            ItemStack ordinary = box(new ItemStack(Material.SHULKER_BOX), 0, heal, 5, tinted);
            ItemStack shellOnly = box(shellEmpty, 0, speed, 1, heal);
            ItemStack shellLegacy = box(shellEmpty, 3, heal, 26, tinted);
            ItemStack potionOnly = box(new ItemStack(Material.SHULKER_BOX), 0, potionEmpty, 1, heal);
            ItemStack positiveDamage = box(item("shulker_box[minecraft:damage=2]"), 3, heal, 26, speed);
            ItemStack smallerBatch = box(new ItemStack(Material.SHULKER_BOX), 0, speed, 1, ItemStack.empty());
            ItemStack bothLegacy = box(shellEmpty, 3, heal, 26, potionEmpty);
            ItemStack outerMeaningful = box(shellMarked, 3, heal, 26, speed);
            ItemStack potionMeaningful = box(new ItemStack(Material.SHULKER_BOX), 3, heal, 26, potionMarked);
            ItemStack longPotion = box(new ItemStack(Material.SHULKER_BOX), 3, heal, 26, potion(PotionType.LONG_SWIFTNESS));
            ItemStack slash = box(new ItemStack(Material.SHULKER_BOX), 3, heal, 26, speed.withType(Material.SPLASH_POTION));
            ItemStack renamed = ordinary.clone();
            renamed.editMeta(meta -> meta.displayName(Component.text("Named box")));
            ItemStack namedPotion = speed.clone();
            namedPotion.editMeta(meta -> meta.displayName(Component.text("Named potion")));
            ItemStack namedPotionBox = box(new ItemStack(Material.SHULKER_BOX), 3, heal, 26, namedPotion);
            ItemStack mixedOriginal = box(new ItemStack(Material.SHULKER_BOX), 0, heal, 1, new ItemStack(Material.DIAMOND));
            ItemStack mixedStored = box(new ItemStack(Material.SHULKER_BOX), 1, heal, 0, new ItemStack(Material.DIAMOND));
            ItemStack amountChange = box(new ItemStack(Material.SHULKER_BOX), 1, heal, 0, heal);
            ItemStack colorShell = box(new ItemStack(Material.PINK_SHULKER_BOX), 0, speed, 1, heal);
            if (!hasData(shellLegacy) || bothLegacy.getData(DataComponentTypes.CONTAINER).contents().stream().noneMatch(MarketStockAcceptance::hasData)) {
                throw new AssertionError("Empty metadata lost when building fixture");
            }
            int same = check(inventory, "ordinary_same", original, original);
            int reordered = check(inventory, "ordinary_reordered_color", original, ordinary);
                        if (same != 1) throw new AssertionError("identical stock baseline");
            inventory.clear();
            inventory.setItem(0, ordinary.clone());
            emit("raw_template_reordered_color", count(inventory, original));
            getLogger().info("MARKET STOCK DATA original=" + keys(original) + " saved=" + keys(saved(original))
                + " candidate=" + keys(ordinary));
            check(inventory, "empty_shell_only", original, shellOnly);
            check(inventory, "empty_shell_reordered", original, shellLegacy);
            check(inventory, "empty_shell_listing_reverse", shellLegacy, original);
            check(inventory, "empty_potion_only", original, potionOnly);
            check(inventory, "empty_shell_and_potion", original, bothLegacy);
            check(inventory, "empty_shell_and_potion_listing_reverse", bothLegacy, original);
            require(inventory, "nonempty_shell", original, outerMeaningful, 0);
            require(inventory, "nonempty_potion", original, potionMeaningful, 0);
            require(inventory, "meaningful_duration", original, longPotion, 0);
            require(inventory, "delivery_form", original, slash, 0);
            require(inventory, "named_outer", original, renamed, 0);
            require(inventory, "named_inner", original, namedPotionBox, 0);
            require(inventory, "mixed_order_remains_exact", mixedOriginal, mixedStored, 0);
            require(inventory, "different_quantity_distribution", original, amountChange, 0);
            require(inventory, "different_shell_material", original, colorShell, 0);
            require(inventory, "different_total_count", original, smallerBatch, 0);
            require(inventory, "nonzero_damage", original, positiveDamage, 0);
            inventory.clear();
            inventory.setItem(0, ordinary.clone());
            inventory.setItem(1, bothLegacy.clone());
            inventory.setItem(2, longPotion.clone());
            inventory.setItem(3, potionMeaningful.clone());
            ItemStack template = saved(original);
            byte[] savedBefore = template.serializeAsBytes();
            int count = count(inventory, template);
            if (!Arrays.equals(savedBefore, template.serializeAsBytes())) throw new AssertionError("Saved template mutated");
            emit("barrel_fill", count);
            emit("strict_payment", ItemStackMatch.INSTANCE.countSimilar(inventory, template));
            @SuppressWarnings("unchecked")
            Function1<ItemStack, Boolean> matcher = (Function1<ItemStack,Boolean>) call("stockMatcher", template);
            var sale = InventoryTransfersKt.removeAndCollectSimilar(inventory, template, count, matcher);
            if (!sale.getSecond().isEmpty() || count > 0 && !sale.getFirst().getFirst().equals(ordinary)
                || !Objects.equals(inventory.getItem(2), longPotion) || !Objects.equals(inventory.getItem(3), potionMeaningful)) {
                throw new AssertionError("Exact stocked variant / rejecting items inventory invariant");
            }
            if (count == 2 && (!sale.getFirst().getLast().equals(bothLegacy) || inventory.getItem(1) != null)) {
                throw new AssertionError("Empty metadata variant not removed and returned intact");
            }
            var armor = item("diamond_chestplate[minecraft:repair_cost=1]");
            var armorHistory = item("diamond_chestplate[minecraft:repair_cost=5,minecraft:custom_data={}]");
            var armorMeaningful = item("diamond_chestplate[minecraft:repair_cost=5,minecraft:custom_data={verification:1}]");
            require(inventory, "armor_empty_and_repair_history", armor, armorHistory, 1);
            require(inventory, "armor_nonempty_data", armor, armorMeaningful, 0);
            getLogger().info("MARKET STOCK ACCEPTANCE COMPLETE");
        } catch (Exception | LinkageError | AssertionError e) {
            getLogger().log(java.util.logging.Level.SEVERE,"MARKET STOCK ACCEPTANCE FAILED",e);
        }
    }

    private static ItemStack item(String material) {
        return Bukkit.getItemFactory().createItemStack("minecraft:"+material);
    }

    private static ItemStack appendData(ItemStack from, String material) {
        ItemStack to = item(material);
        to.setData(DataComponentTypes.POTION_CONTENTS, from.getData(DataComponentTypes.POTION_CONTENTS));
        return to;
    }

    private static String keys(ItemStack item) {
        return item.getDataTypes().stream().map(type -> type.getKey().toString()).sorted().toList().toString();
    }

    private static boolean hasData(ItemStack item) {
        return item.getDataTypes().stream().anyMatch(type -> type.getKey().toString().equals("minecraft:custom_data"));
    }

    private static ItemStack potion(PotionType type) {
        ItemStack stack = new ItemStack(Material.POTION);
        stack.editMeta(PotionMeta.class, meta -> meta.setBasePotionType(type));
        return stack;
    }

    private static ItemStack box(ItemStack shell, int firstSlot, ItemStack first, int secondSlot, ItemStack second) {
        ItemStack[] slots = new ItemStack[27];
        Arrays.setAll(slots, i -> ItemStack.empty());
        slots[firstSlot] = first;
        slots[secondSlot] = second;
        ItemStack stack = shell.clone();
        stack.setData(DataComponentTypes.CONTAINER, io.papermc.paper.datacomponent.item.ItemContainerContents.containerContents(Arrays.asList(slots)));
        return stack;
    }

    private static ItemStack saved(ItemStack template) {
        return ItemStackSerializer.INSTANCE.deserialize(ItemStackSerializer.INSTANCE.serialize(template.clone()));
    }

    private Object call(String name, Object... args) throws Exception {
        for (var method : ItemStackMatch.class.getMethods()) {
            if (method.getName().equals(name) || method.getName().startsWith(name + "$"))
                return method.invoke(ItemStackMatch.INSTANCE, args);
        }
        throw new NoSuchMethodException(name);
    }

    private int count(Inventory inventory, ItemStack template) throws Exception {
        return (Integer) call("countStock", inventory, template);
    }

    private int check(Inventory inventory, String label, ItemStack template, ItemStack candidate) throws Exception {
        inventory.clear();
        inventory.setItem(0, candidate.clone());
        int result = count(inventory, saved(template));
        emit(label, result);
        return result;
    }

    private void require(Inventory inventory, String label, ItemStack template, ItemStack candidate, int wanted) throws Exception {
        if (check(inventory, label, template, candidate) != wanted) throw new AssertionError(label);
    }

    private void emit(String label, int value) {
        getLogger().info("MARKET STOCK RESULT " + label + "=" + value);
    }
}
