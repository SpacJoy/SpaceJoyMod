package net.spacejoy.mod.compat.iris;

import java.lang.reflect.Field;

import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 开光影时关掉 Unbound 特效的 OIT（顺序无关透明）渲染，改走普通透明通道。
 *
 * <h2>为什么</h2>
 * MC 26.3 的 {@code RenderSetup} 里有<b>两套独立</b>的渲染管线：
 * <pre>
 * final RenderPipeline pipeline;        // 普通管线，Iris 会劫持做 shader 替换
 * final OitPipelineSet oitPipelineSet;  // OIT 管线集，Iris 完全不碰
 * </pre>
 * Unbound 的飞船力场、射线、BOSS 光束全都挂了 OIT：
 * {@code field_glow} 用 {@code OIT_ENERGY_SWIRL}、{@code field_tint} 用 {@code OIT_EYES}，
 * {@code ray_*} / {@code boss_beam_*} 同理。
 *
 * <p>而 <b>Iris 里没有任何 OIT 适配代码</b>（全包搜索 {@code OitPipelineSet} / {@code OitStage}
 * 只在 sodium 区块渲染和粒子引擎的 mixin 里各出现一次，与本问题无关）。
 * OIT 的 accumulate 阶段会往多个渲染目标写数据，光影包接管帧缓冲后不知道这些附加目标的存在，
 * 读到的是上一帧残留或未初始化的内容 —— 这就是屏幕上那些彩色放射条纹。
 *
 * <p>这个假设能解释所有观察到的现象：
 * <ul>
 *   <li><b>特定角度才出现</b>：OIT 依赖深度边界（depth bounds）阶段，视角变了深度关系就变</li>
 *   <li><b>拿在手上稳定出现</b>：手持渲染走独立 pass，OIT 状态固定</li>
 *   <li><b>外太空/其他星球正常</b>：那些维度没有光影生效，OIT 按原版跑</li>
 *   <li><b>换任何光影包都一样</b>：与具体包无关，是 OIT 与光影帧缓冲的通用冲突</li>
 *   <li><b>之前所有针对 Iris 映射的修复都无效</b>：改的根本不是这条路径</li>
 * </ul>
 *
 * <h2>修法</h2>
 * 在 {@code RenderKind.Builder#build()} 的 HEAD 把 {@code oit} 字段改成 {@code Oit.NONE}。
 * {@code NONE} 在 Unbound 自己的语义里就是「不用 OIT」——它 {@code NONE} 是枚举的第一项，
 * 而 {@code build()} 里对 {@code NONE} 走的是 {@code default} 分支，即不调
 * {@code setOitPipelines(...)}，退回普通透明排序渲染。
 *
 * <p>为什么在 {@code build()} 而不是提前拦某个入口：{@code build()} 是所有
 * {@code RenderType} 的唯一出口（{@code FieldPainter} / {@code RayPainter} /
 * {@code BossBeamRenderer} 全都走它），一处改动覆盖全部特效，不用逐个跟。
 * 而且它的签名 {@code ()Lnet/minecraft/client/renderer/rendertype/RenderType;}
 * 不含任何 Unbound 的类型，注入参数只有 {@code CallbackInfo}，不会有描述符问题。
 */
public final class UnboundOitCompat {

    /** 反射拿到的 {@code RenderKind.Oit.NONE}。 */
    private static Object oitNone;
    /** 反射拿到的 {@code RenderKind.Builder.oit} 字段。 */
    private static Field oitField;
    /** 解析过就不再重试。 */
    private static boolean resolved;

    /**
     * 光影是否在用：{@code RenderCompat.shaders()} 内部有 250ms 节流，
     * 但 {@code build()} 一次资源重载就可能被调几十次，再缓存一层更稳。
     *
     * <p>不永久缓存：玩家中途切光影时要能立刻生效。
     */
    private static Boolean shaderActive;
    private static long shaderCheckedAt;

    private UnboundOitCompat() {
    }

    /**
     * 把 builder 实例的 {@code oit} 字段改成 {@code NONE}。
     *
     * <p>只在开光影时动：没开光影时 OIT 本来工作正常，改了反而丢效果。
     *
     * @param builder {@code RenderKind.Builder} 实例
     */
    public static void disableOitUnderShaders(Object builder) {
        if (builder == null) {
            return;
        }
        if (!SpaceJoyConfig.isUnboundOitFix()) {
            return;
        }
        if (!isShaderPackActive()) {
            return;
        }
        if (!resolve()) {
            return;
        }
        try {
            Object current = oitField.get(builder);
            // 已经是 NONE 就不用动。
            if (current == oitNone) {
                return;
            }
            oitField.set(builder, oitNone);
            SpaceJoyMod.LOGGER.info("[unbound-oit] 关掉 {} 的 OIT，改走普通透明", nameOf(builder));
        } catch (Throwable t) {
            SpaceJoyMod.LOGGER.warn("[unbound-oit] 改写 OIT 失败：{}", t.toString());
        }
    }

    /** 解析 {@code RenderKind.Oit.NONE} 与 {@code RenderKind.Builder.oit}。 */
    private static synchronized boolean resolve() {
        if (resolved) {
            return oitNone != null && oitField != null;
        }
        resolved = true;
        try {
            ClassLoader cl = UnboundOitCompat.class.getClassLoader();
            Class<?> oit = Class.forName("me.moltea.unbound.mc.render.RenderKind$Oit", true, cl);
            for (Object constant : oit.getEnumConstants()) {
                // 用 name() 比对，不依赖枚举顺序。
                if ("NONE".equals(((Enum<?>) constant).name())) {
                    oitNone = constant;
                    break;
                }
            }
            Class<?> builder = Class.forName("me.moltea.unbound.mc.render.RenderKind$Builder", true, cl);
            Field f = builder.getDeclaredField("oit");
            f.setAccessible(true);
            oitField = f;
        } catch (Throwable t) {
            // 没装 Unbound 或换版本改了字段名：功能静默失效，不影响游戏。
            SpaceJoyMod.LOGGER.debug("[unbound-oit] 解析符号失败：{}", t.toString());
        }
        return oitNone != null && oitField != null;
    }

    /** 取 builder 的 {@code name} 字段（管线名），拿不到就退回类名。 */
    private static String nameOf(Object builder) {
        try {
            Field f = builder.getClass().getDeclaredField("name");
            f.setAccessible(true);
            Object v = f.get(builder);
            if (v != null) {
                return v.toString();
            }
        } catch (Throwable ignored) {
            // 忽略，退回类名。
        }
        return builder.getClass().getSimpleName();
    }

    /**
     * 问 Unbound 当前有没有在用光影包。
     *
     * <p>直接复用它自己的 {@code RenderCompat.shaders()}：那个方法已经把
     * 「装了光影模组没 / 反射失败没」处理好了。
     */
    private static boolean isShaderPackActive() {
        long now = System.currentTimeMillis();
        // 1 秒内复用上次结果，足够跟上游戏内切光影的操作，也不会被高频调用拖慢。
        if (shaderActive != null && now - shaderCheckedAt < 1000L) {
            return shaderActive;
        }
        boolean active = false;
        try {
            Class<?> compat = Class.forName("me.moltea.unbound.client.RenderCompat");
            Object result = compat.getMethod("shaders").invoke(null);
            active = Boolean.TRUE.equals(result);
        } catch (Throwable ignored) {
            // 问不到就当没开。
        }
        shaderActive = active;
        shaderCheckedAt = now;
        return active;
    }
}
