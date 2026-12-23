package com.chinaex123.corrupted_wine_fox.data;

import com.chinaex123.corrupted_wine_fox.CorruptedWineFox;
import com.chinaex123.corrupted_wine_fox.data.loot.BossSpellChanceCondition;
import com.chinaex123.corrupted_wine_fox.data.loot.BossSpellFunction;
import com.chinaex123.corrupted_wine_fox.init.CWFItems;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.EntryGroup;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.functions.SetItemDamageFunction;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

import java.util.function.BiConsumer;

public class MODLootTableSubProvider implements LootTableSubProvider {
    public static final ResourceKey<LootTable> BOSS_LOOT_TABLE = ResourceKey.create(Registries.LOOT_TABLE,
            ResourceLocation.fromNamespaceAndPath(CorruptedWineFox.MODID, "entities/corrupted_wine_fox"));

    private final HolderLookup.Provider registries;

    public MODLootTableSubProvider(HolderLookup.Provider registries) {
        this.registries = registries;
    }

    @Override
    public void generate(BiConsumer<ResourceKey<LootTable>, LootTable.Builder> output) {
        output.accept(BOSS_LOOT_TABLE, LootTable.lootTable()
                .withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .add(LootItem.lootTableItem(CWFItems.DRAGON_SCYTHE.get())
                                .apply(SetItemDamageFunction.setDamage(UniformGenerator.between(0.01F, 1.0F)))))
                .withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .add(LootItem.lootTableItem(ItemRegistry.SCROLL.get())
                                .when(BossSpellChanceCondition.builder())
                                .apply(BossSpellFunction.builder())))
                .withPool(LootPool.lootPool()
                        .setRolls(ConstantValue.exactly(1.0F))
                        .add(EntryGroup.list(
                                countEntry(ItemRegistry.INK_LEGENDARY.get(), 0.0F, 1.0F),
                                countEntry(Items.DIAMOND, 3.0F, 8.0F),
                                countEntry(Items.NETHERITE_SCRAP, 0.0F, 4.0F),
                                countEntry(ItemRegistry.CINDER_ESSENCE.get(), 0.0F, 1.0F)))));
    }

    private LootPoolEntryContainer.Builder<?> countEntry(ItemLike item, float min, float max) {
        return LootItem.lootTableItem(item)
                .apply(SetItemCountFunction.setCount(UniformGenerator.between(min, max)))
                .apply(EnchantedCountIncreaseFunction.lootingMultiplier(this.registries,
                        UniformGenerator.between(0.0F, 1.0F)));
    }
}
