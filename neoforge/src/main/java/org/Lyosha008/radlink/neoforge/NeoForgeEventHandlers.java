package org.Lyosha008.radlink.neoforge;

import net.neoforged.neoforge.common.NeoForge;

final class NeoForgeEventHandlers {
    private NeoForgeEventHandlers() {
    }

    static void registerAll() {
        NeoForge.EVENT_BUS.addListener(NeoForgeArmInteractionHandler::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(NeoForgeArmInteractionHandler::onAttackEntity);
        NeoForge.EVENT_BUS.addListener(NeoForgeArmInteractionHandler::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(NeoForgeArmInteractionHandler::onBlockInteract);
        NeoForge.EVENT_BUS.addListener(NeoForgeArmInteractionHandler::onLeftClickBlock);
        NeoForge.EVENT_BUS.addListener(NeoForgeArmInteractionHandler::onItemUse);
        NeoForge.EVENT_BUS.addListener(NeoForgeArmInteractionHandler::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onServerTick);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerChangedDimension);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerItemPickup);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerCraftItem);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onBlockPlace);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerAttackBlock);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerAttackEntity);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onPlayerInteractEntity);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onLivingDamage);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onItemToss);
        NeoForge.EVENT_BUS.addListener(NeoForgeScriptRuntime::onItemUseFinished);
        NeoForge.EVENT_BUS.addListener(NeoForgeCommandRegistry::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(NeoForgeCustomCommandLoader::onAddReloadListener);
    }
}