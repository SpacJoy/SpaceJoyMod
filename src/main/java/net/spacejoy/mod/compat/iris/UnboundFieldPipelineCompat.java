package net.spacejoy.mod.compat.iris;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 修 Unbound 的力场管线在开光影时渲染成「辐射状彩虹碎光」的问题。
 *
 * <h2>现象</h2>
 * 开光影后，飞船的力场光柱（拿在手上、或放在地上远处看）会炸成一片粉紫/绿色放射条纹，
 * 并伴随白爆。关掉光影完全正常。
 *
 * <h2>根因</h2>
 * Unbound 的 {@code FieldPainter} 用两条自定义管线画力场：
 * <ul>
 *   <li>{@code field_glow} —— {@code BlendMode.LIGHTNING}（加色混合）+ {@code ALPHA_CUTOUT=0.02}</li>
 *   <li>{@code field_tint} —— 无混合 + {@code ALPHA_CUTOUT=0.004}</li>
 * </ul>
 * 两条都用 {@code DefaultVertexFormat.ENTITY}。Unbound 的 {@code RenderCompat} 把它们登记成
 * {@code Program.EMISSIVE_ENTITIES}，光影下由 Iris 的 {@code ShaderKey.findBestMatch} 解析成
 * {@code ENTITIES_EYES_TRANS}。
 *
 * <p>日志里这两条显示 {@code Found fine program match}（fine 是该函数里<b>最高</b>一档匹配，
 * 需要 program、vertexFormat、alphaTest 三项全中），说明<b>选中的 shader 本身没问题</b>。
 * 真正的问题是状态冲突：Iris 的 {@code entities_eyes_trans} 程序自带混合状态与 alpha 处理，
 * 而 Unbound 的管线声明里已经带了 {@code LIGHTNING} 加色混合 ——
 * 两层混合同样作用于一段顶点数据，加色被叠加放大，就炸成了彩虹条纹。
 *
 * <h2>修法</h2>
 * 把这两条管线在光影下改成 {@code Program.NONE}。
 *
 * <p>{@code NONE} 在 Unbound 里的语义是「不做 Iris 映射」，也就是走回原版管线
 * —— 这不是我们发明的用法：Unbound 自己就把它用在 {@code sky_canvas_behind}、
 * {@code anomaly_sky_behind}、{@code field_glow_stored}、{@code field_tint_stored}、
 * {@code cloud_veil} 上，都是「宁可不用光影效果也不要渲染错」的场合。
 *
 * <p>代价：光影下力场不再受光影包的光照/泛光影响，显示的是 Unbound 自己的发光效果。
 * 相比「炸成一团彩虹」，这是明显更好的结果，也让力场回到看得清的状态。
 *
 * <h2>实现注意</h2>
 * {@code RenderCompat.PROGRAMS} 是 {@code Map.ofEntries(...)} 建出来的<b>不可变</b> map，
 * 直接 {@code put} 会抛 {@code UnsupportedOperationException}。所以这里反射取出整个字段，
 * 复制成 {@link HashMap}、改掉两条、再整体写回去。</p>
 *
 * <p>时机很关键：必须在 {@code RenderCompat} 的静态初始化跑完之后、它的 {@code built(...)}
 * 被调用之前改。选在 {@code RenderCompat.built} 的 HEAD 处注入（见
 * {@code UnboundFieldPipelineMixin}），那时静态块一定已经执行过。</p>
 */
public final class UnboundFieldPipelineCompat {

    /** 要改的两条管线。键是 {@code RenderCompat.PROGRAMS} 里的 path（不含 {@code pipeline/} 前缀）。 */
    private static final String[] FIELD_PIPELINES = {
            "pipeline/field_glow",
            "pipeline/field_tint",
    };

    /** 改过一次就够；{@code RenderCompat} 的静态块只跑一次。 */
    private static boolean applied;

    /** 反射得到的 {@code RenderCompat.Program.NONE} 枚举常量。 */
    private static Object programNone;

    private UnboundFieldPipelineCompat() {
    }

    /**
     * 把力场管线在光影下退回原版渲染。幂等，重复调用只生效一次。
     *
     * <p>只在该装光影时才动：没开光影时这些管线本来就走原版路径，
     * 改表反而可能干扰 Unbound 自己的判断。
     */
    public static synchronized void applyIfShadersActive() {
        if (applied) {
            return;
        }
        if (!SpaceJoyConfig.isUnboundFieldFix()) {
            return;
        }
        if (!isShaderPackActive()) {
            return;
        }
        applied = true;
        try {
            Class<?> compat = Class.forName("me.moltea.unbound.client.RenderCompat");
            Class<?> programEnum = Class.forName("me.moltea.unbound.client.RenderCompat$Program");
            programNone = enumConstant(programEnum, "NONE");
            if (programNone == null) {
                SpaceJoyMod.LOGGER.warn("[unbound-field] 找不到 RenderCompat.Program.NONE，跳过");
                return;
            }

            Field programsField = compat.getDeclaredField("PROGRAMS");
            programsField.setAccessible(true);
            Object raw = programsField.get(null);
            if (!(raw instanceof Map<?, ?> original)) {
                SpaceJoyMod.LOGGER.warn("[unbound-field] RenderCompat.PROGRAMS 不是 Map，跳过");
                return;
            }

            // 原 map 是 Map.ofEntries 的不可变实现，只能整体替换。
            Map<Object, Object> replacement = new HashMap<>(original);
            int changed = 0;
            for (String key : FIELD_PIPELINES) {
                Object previous = replacement.put(key, programNone);
                if (previous != null && previous != programNone) {
                    changed++;
                }
            }
            if (changed == 0 && replacement.equals(original)) {
                // 已经都是 NONE（或键不存在），不写回去免得制造无谓差异。
                return;
            }
            programsField.set(null, replacement);
            if (SpaceJoyConfig.isDebugLog()) {
                SpaceJoyMod.LOGGER.info("[unbound-field] 光影下把 {} 条力场管线退回原版渲染（原为 EMISSIVE_ENTITIES）", changed);
            }
        } catch (ClassNotFoundException e) {
            // 没装 Unbound：正常，什么都不做。
        } catch (Throwable t) {
            SpaceJoyMod.LOGGER.warn("[unbound-field] 调整力场管线失败：{}", t.toString());
        }
    }

    /**
     * 问 Iris 当前有没有在用光影包。
     *
     * <p>优先问 Unbound 自己的 {@code RenderCompat.shaders()} —— 它已经把
     * 「光影装了没 / 包在用没 / 反射失败没」这些情况都封好了，
     * 我们没必要再实现一遍，也不该绕过它的 {@code broken} 兜底。
     */
    private static boolean isShaderPackActive() {
        try {
            Class<?> compat = Class.forName("me.moltea.unbound.client.RenderCompat");
            Method shaders = compat.getMethod("shaders");
            Object result = shaders.invoke(null);
            return Boolean.TRUE.equals(result);
        } catch (Throwable t) {
            // 问不到就当没开，宁可不改。
            return false;
        }
    }

    /** 取枚举常量，拿不到返回 null（换版本时枚举名可能要跟着改）。 */
    private static Object enumConstant(Class<?> enumType, String name) {
        for (Object constant : enumType.getEnumConstants()) {
            if (constant.toString().equals(name)) {
                return constant;
            }
        }
        return null;
    }

    /** 诊断用：本修复当前是否已经生效。 */
    public static boolean isApplied() {
        return applied;
    }
}
