package dev.headband;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Swaps the netherite helmet's worn look for the headband.
 * Armor points, toughness and durability stay exactly like netherite; only the visuals change.
 */
public class HeadbandMod implements ModInitializer {
    public static final String MOD_ID = "headband";

    public static final ResourceKey<EquipmentAsset> HEADBAND_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(MOD_ID, "headband"));

    @Override
    public void onInitialize() {
        DefaultItemComponentEvents.MODIFY.register(context ->
                context.modify(Items.NETHERITE_HELMET, builder ->
                        builder.set(DataComponents.EQUIPPABLE,
                                Equippable.builder(EquipmentSlot.HEAD)
                                        .setEquipSound(SoundEvents.ARMOR_EQUIP_NETHERITE)
                                        .setAsset(HEADBAND_ASSET)
                                        .build())));
    }
}
