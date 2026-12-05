package com.lsobodymod.compat.playeranim;

import com.lsobodymod.LSOBodyMod;
import com.lsobodymod.api.IBodyModificationCapability;
import com.lsobodymod.api.LimbState;
import com.lsobodymod.api.LimbTrackType;
import com.lsobodymod.api.ProstheticSlot;
import com.lsobodymod.capability.BodyModificationProvider;
import com.lsobodymod.client.ToolHandClientHelper;
import com.lsobodymod.compat.tacz.TaczCompat;
import com.lsobodymod.logic.PowerAndCoreLogic;
import com.lsobodymod.logic.ToolHandHandler;
import com.lsobodymod.registry.ModTags;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.impl.IUpperPartHelper;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.ModList;

import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Soft-compatibility bridge for PlayerAnimator.
 * All PlayerAnimator classes are isolated in {@link ClientImpl} behind {@link #isLoaded()}.
 */
public final class PlayerAnimBridge {
    public static final String MOD_ID = "playeranimator";

    private PlayerAnimBridge() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    public static void init() {
        if (isLoaded()) {
            ClientImpl.init();
        }
    }

    public static void updatePlayerAnim(AbstractClientPlayer player) {
        if (isLoaded() && player != null) {
            ClientImpl.updatePlayerAnim(player);
        }
    }

    public static void markLowerPart(Object renderLayer) {
        if (isLoaded() && renderLayer != null) {
            ClientImpl.markLowerPart(renderLayer);
        }
    }

    public static void clearCache() {
        if (isLoaded()) {
            ClientImpl.clearCache();
        }
    }

    public static void pruneInactive(Collection<? extends net.minecraft.world.entity.player.Player> activePlayers) {
        if (isLoaded()) {
            ClientImpl.pruneInactive(activePlayers);
        }
    }

    public static boolean isFirstPersonPass() {
        return isLoaded() && ClientImpl.isFirstPersonPass();
    }

    public static boolean shouldShowArmInFirstPersonPass(AbstractClientPlayer player, HumanoidArm arm) {
        return isLoaded() && player != null && ClientImpl.shouldShowArmInFirstPersonPass(player, arm);
    }

    @OnlyIn(Dist.CLIENT)
    private static final class ClientImpl {
        private static final ResourceLocation LAYER_ID = new ResourceLocation(LSOBodyMod.MODID, "limb_anim");
        private static final Map<UUID, ResourceLocation> LAST_PLAYED = new ConcurrentHashMap<>();

        private ClientImpl() {
        }

        private static void init() {
            PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                    LAYER_ID,
                    42,
                    player -> new ModifierLayer<>()
            );
        }

        private static void markLowerPart(Object renderLayer) {
            if (renderLayer instanceof IUpperPartHelper upperPartHelper) {
                upperPartHelper.setUpperPart(false);
            }
        }

        private static void clearCache() {
            LAST_PLAYED.clear();
        }

        private static void pruneInactive(Collection<? extends net.minecraft.world.entity.player.Player> activePlayers) {
            if (LAST_PLAYED.isEmpty()) {
                return;
            }
            Set<UUID> activeIds = new HashSet<>();
            if (activePlayers != null) {
                for (net.minecraft.world.entity.player.Player p : activePlayers) {
                    activeIds.add(p.getUUID());
                }
            }
            LAST_PLAYED.keySet().retainAll(activeIds);
        }

        private static boolean isFirstPersonPass() {
            return FirstPersonMode.isFirstPersonPass();
        }

        private static boolean shouldShowArmInFirstPersonPass(AbstractClientPlayer player, HumanoidArm arm) {
            if (player instanceof IAnimatedPlayer animated) {
                FirstPersonConfiguration cfg = animated.playerAnimator_getAnimation().getFirstPersonConfiguration();
                if (cfg != null) {
                    return arm == HumanoidArm.LEFT ? cfg.isShowLeftArm() : cfg.isShowRightArm();
                }
            }
            return true;
        }

        @SuppressWarnings("unchecked")
        private static void updatePlayerAnim(AbstractClientPlayer player) {
            IAnimation rawLayer = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
            if (!(rawLayer instanceof ModifierLayer<?> rawModLayer)) {
                return;
            }
            ModifierLayer<IAnimation> layer = (ModifierLayer<IAnimation>) rawModLayer;

            if (TaczCompat.isHoldingGun(player)) {
                fadeOutIfActive(player, layer);
                return;
            }

            IBodyModificationCapability cap = BodyModificationProvider.get(player).orElse(null);
            if (cap == null) {
                fadeOutIfActive(player, layer);
                return;
            }

            boolean offhandLeft = player.getMainArm().getOpposite() == HumanoidArm.LEFT;
            ProstheticSlot offhandSlot = offhandLeft ? ProstheticSlot.LEFT_HAND : ProstheticSlot.RIGHT_HAND;
            boolean toolEquipped = isToolHandEquipped(cap, offhandSlot);
            if (!toolEquipped) {
                ProstheticSlot otherSlot = offhandLeft ? ProstheticSlot.RIGHT_HAND : ProstheticSlot.LEFT_HAND;
                if (isToolHandEquipped(cap, otherSlot)) {
                    offhandLeft = !offhandLeft;
                    toolEquipped = true;
                }
            }
            if (!toolEquipped) {
                fadeOutIfActive(player, layer);
                return;
            }

            int animCode = resolveToolHandAnimCode(player, cap);
            ResourceLocation targetAnimId = resolveAnimLocation(animCode, offhandLeft);
            ResourceLocation prevAnimId = LAST_PLAYED.get(player.getUUID());
            if (Objects.equals(prevAnimId, targetAnimId) && (targetAnimId == null || layer.isActive())) {
                return;
            }

            if (targetAnimId == null) {
                fadeOutIfActive(player, layer);
                return;
            }

            KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(targetAnimId);
            if (anim == null) {
                LAST_PLAYED.remove(player.getUUID());
                return;
            }

            LAST_PLAYED.put(player.getUUID(), targetAnimId);
            KeyframeAnimationPlayer animPlayer = new KeyframeAnimationPlayer(anim)
                    .setFirstPersonMode(FirstPersonMode.DISABLED);
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.INOUTSINE), animPlayer);
        }

        private static void fadeOutIfActive(AbstractClientPlayer player, ModifierLayer<IAnimation> layer) {
            if (LAST_PLAYED.remove(player.getUUID()) != null) {
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.INOUTSINE), null);
            }
        }

        private static boolean isToolHandEquipped(IBodyModificationCapability cap, ProstheticSlot slot) {
            LimbState state = cap.getLimbState(slot);
            return state != null
                    && !state.isAmputated()
                    && state.getTrackType() == LimbTrackType.MECH_PROSTHETIC
                    && state.getProstheticStack().is(ModTags.Items.MECH_TOOL_HANDS);
        }

        private static int resolveToolHandAnimCode(AbstractClientPlayer player, IBodyModificationCapability cap) {
            int localMining = ToolHandClientHelper.getLocalMiningAnimCode(player);
            if (localMining != 0) {
                return localMining;
            }
            if (cap.getToolHandAnimTicks() > 0) {
                return cap.getToolHandAnimState();
            }
            return 0;
        }

        private static ResourceLocation resolveAnimLocation(int animCode, boolean isLeft) {
            String side = isLeft ? "left" : "right";
            return switch (animCode) {
                case 1 -> new ResourceLocation(LSOBodyMod.MODID, "tool_hand_drill_" + side);
                case 2 -> new ResourceLocation(LSOBodyMod.MODID, "tool_hand_saw_" + side);
                case 3 -> new ResourceLocation(LSOBodyMod.MODID, "tool_hand_process_" + side);
                case 4 -> new ResourceLocation(LSOBodyMod.MODID, "tool_hand_morph_" + side);
                default -> null;
            };
        }
    }
}
