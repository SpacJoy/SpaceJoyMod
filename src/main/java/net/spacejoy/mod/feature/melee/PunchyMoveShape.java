package net.spacejoy.mod.feature.melee;

import net.minecraft.client.player.LocalPlayer;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 按 Punchy Moves 当前正在播的攻击动画名，挑一个合适的挥击形状。
 *
 * <p>Punchy Moves 是闭源模组，没有任何公开接口能问「现在播的是哪段攻击动画」，连击段号和动画片段
 * 都藏在私有字段里。这里不引它的类，全部走反射：类名、字段名用字符串查，查不到就直接回退默认形状。
 * Punchy Moves 一旦改名或升版本，这里只会静默退回横扫带，不会崩游戏。
 *
 * <p>时序上要注意：Punchy Moves 在 {@code Minecraft.startAttack} 里只是登记一次主手动作，动画片段要等到
 * 它自己的 tick 才真正开始播。所以攻击那一瞬间读到的，是上一刀的动画名。按武器类别前缀选拼击形状时
 * 这个偏差不要紧（同一把武器的动画名前缀都一样），第一刀读不到片段，直接用默认形状。
 */
public final class PunchyMoveShape {
    private static final String ENGINE_CLASS = "punchymoves.client.PlayerAnimationEngine";
    private static final String PLAYERS_FIELD = "PLAYERS";
    private static final String CONTROLLER_FIELD = "controller";
    private static final String CLIP_FIELD = "clip";

    /** Punchy Moves 的攻击层，按优先级排：先看专门的攻击层，再看通用的挥动层。 */
    private static final List<String> ATTACK_LAYERS = List.of(
            "swordAttack", "spearAttack", "tridentAttack", "toolSwing", "punch");

    /** 动画名含这些词 → 直刺。 */
    private static final List<String> THRUST_WORDS = List.of(
            "spear", "trident", "lunge", "stab", "thrust");
    /** 动画名含这些词 → 竖劈。 */
    private static final List<String> CHOP_WORDS = List.of(
            "axe", "mace", "hammer", "chop", "overhead", "slam", "vertical");

    private PunchyMoveShape() {
    }

    /**
     * 读 Punchy Moves 当前正在播的攻击动画名，换算成挥击形状。
     *
     * @return 没装 Punchy Moves、反射失败、或当前没有攻击片段在播 → {@link MeleeHitbox#HORIZONTAL_PLANE}
     */
    public static MeleeHitbox resolve(LocalPlayer player) {
        if (player == null) {
            return MeleeHitbox.HORIZONTAL_PLANE;
        }
        String clipName = readCurrentAttackClipName(player);
        if (clipName == null || clipName.isBlank()) {
            return MeleeHitbox.HORIZONTAL_PLANE;
        }
        String name = clipName.toLowerCase(Locale.ROOT);
        if (containsAny(name, THRUST_WORDS)) {
            return MeleeHitbox.FORWARD_BOX;
        }
        if (containsAny(name, CHOP_WORDS)) {
            return MeleeHitbox.VERTICAL_PLANE;
        }
        return MeleeHitbox.HORIZONTAL_PLANE;
    }

    private static boolean containsAny(String name, List<String> words) {
        for (String word : words) {
            if (name.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static String readCurrentAttackClipName(LocalPlayer player) {
        try {
            Class<?> engineClass = Class.forName(ENGINE_CLASS);
            Field playersField = engineClass.getDeclaredField(PLAYERS_FIELD);
            if (!playersField.trySetAccessible()) {
                return null;
            }
            Map<?, ?> players = (Map<?, ?>) playersField.get(null);
            Object state = players == null ? null : players.get(player);
            if (state == null) {
                return null;
            }
            Field controllerField = state.getClass().getDeclaredField(CONTROLLER_FIELD);
            if (!controllerField.trySetAccessible()) {
                return null;
            }
            Object controller = controllerField.get(state);
            if (controller == null) {
                return null;
            }
            for (String layerName : ATTACK_LAYERS) {
                String clipName = readLayerClipName(controller, layerName);
                if (clipName != null && !clipName.isBlank()) {
                    return clipName;
                }
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static String readLayerClipName(Object controller, String layerName) throws ReflectiveOperationException {
        Field layerField = controller.getClass().getDeclaredField(layerName);
        if (!layerField.trySetAccessible()) {
            return null;
        }
        Object layer = layerField.get(controller);
        if (layer == null) {
            return null;
        }
        Field clipField = layer.getClass().getDeclaredField(CLIP_FIELD);
        if (!clipField.trySetAccessible()) {
            return null;
        }
        Object clip = clipField.get(layer);
        if (clip == null) {
            return null;
        }
        // Clip 是 public record，name() 是它的公开访问器。
        return (String) clip.getClass().getMethod("name").invoke(clip);
    }
}
