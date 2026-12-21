package org.Lyosha008.radlink.fabric.content.item;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.resources.ResourceLocation;

public final class FabricArmorMaterial implements ArmorMaterial {
    private final ArmorMaterial base;
    private final int durability;
    private final Integer defense;
    private final String name;

    public FabricArmorMaterial(ArmorMaterial base, int durability, Integer defense, String texture) {
        this.base = base;
        this.durability = durability;
        this.defense = defense;
        this.name = textureName(texture, base.getName());
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return durability > 0 ? durability : base.getDurabilityForType(type);
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return defense == null ? base.getDefenseForType(type) : Math.max(0, defense);
    }

    @Override
    public int getEnchantmentValue() {
        return base.getEnchantmentValue();
    }

    @Override
    public SoundEvent getEquipSound() {
        return base.getEquipSound();
    }

    @Override
    public Ingredient getRepairIngredient() {
        return base.getRepairIngredient();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public float getToughness() {
        return base.getToughness();
    }

    @Override
    public float getKnockbackResistance() {
        return base.getKnockbackResistance();
    }

    private static String textureName(String texture, String fallback) {
        if (texture == null || texture.isBlank()) return fallback;
        String raw = texture.trim();
        ResourceLocation location = ResourceLocation.tryParse(raw.contains(":") ? raw : "radlink:" + raw);
        if (location == null) return fallback;
        String path = location.getPath();
        int slash = path.lastIndexOf('/');
        if (slash >= 0) path = path.substring(slash + 1);
        if (path.endsWith(".png")) path = path.substring(0, path.length() - 4);
        if (path.endsWith("_layer_1") || path.endsWith("_layer_2")) {
            path = path.substring(0, path.length() - 8);
        }
        return path.isBlank() ? fallback : location.getNamespace() + ":" + path;
    }
}