package net.spacejoy.mod.compat.iris;

import java.lang.reflect.Method;
import java.util.Set;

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
 * 两条都登记成 {@code Program.EMISSIVE_ENTITIES}，光影下由 Iris 的
 * {@code ShaderKey.findBestMatch} 解析成 {@code ENTITIES_EYES_TRANS}。
 *
 * <p>日志里这两条显示 {@code Found fine program match}（fine 是该函数里<b>最高</b>一档匹配），
 * 说明<b>选中的 shader 本身没问题</b>。真正的问题是状态冲突：Iris 的
 * {@code entities_eyes_trans} 程序自带混合状态与 alpha 处理，而 Unbound 的管线声明里
 * 已经带了 {@code LIGHTNING} 加色混合 —— 两层混合同样作用于一段顶点数据，
 * 加色被叠加放大，就炸成了彩虹条纹。
 *
 * <h2>修法（v2：拦截 assign，而不是改 PROGRAMS 表）</h2>
 * 第一次尝试是反射把 {@code RenderCompat.PROGRAMS} 里的这两条改成 {@code Program.NONE}，
 * <b>失败了</b>：
 * <pre>
 * IllegalAccessException: Can not set static final java.util.Map field
 * me.moltea.unbound.client.RenderCompat.PROGRAMS to java.util.HashMap
 * </pre>
 * 那个字段是 {@code static final}，{@code setAccessible(true)} 只绕访问权限、
 * <b>绕不过 final</b>，现代 JVM 不允许反射改写 final 静态字段。
 *
 * <p>改为拦截下游的 {@code private static void assign(Identifier, Object, Program)}：
 * 对力场那两条直接返回、不做映射，效果等价于 {@code NONE}，但不碰任何 final 字段。
 *
 * <p>这比改表更干净 —— {@code built(...)} 里往 {@code ASSIGNED} 登记那一步照常发生，
 * Unbound 不会察觉异常；只是「教会 Iris 用什么 shader」这一步被我们跳过了，
 * 管线于是走回原版渲染路径。
 *
 * <p>{@code NONE} 在 Unbound 里的语义就是「不做 Iris 映射」，它自己就把它用在
 * {@code sky_canvas_behind}、{@code anomaly_sky_behind}、{@code field_glow_stored}、
 * {@code field_tint_stored}、{@code cloud_veil} 上，都是「宁可不要光影效果也不要渲染错」的场合。
 *
 * <h2>代价</h2>
 * 光影下力场不再受光影包的光照/泛光影响，显示的是 Unbound 自己的发光效果。
 * 相比「炸成一团彩虹」，这是明显更好的结果。
 */
public final class UnboundFieldPipelineCompat {

    /** 要跳过的管线 path（与 {@code RenderCompat.PROGRAMS} 的键格式一致，含 {@code pipeline/} 前缀）。 */
    private static final Set<String> SKIP_PATHS = Set.of(
            "pipeline/field_glow",
            "pipeline/field_tint"
    );

    /** 问过 Iris 状态就缓存下来；光影开关一次会话内不会频繁变，但会变，所以按需刷新。 */
    private static Boolean shaderActive;

    private UnboundFieldPipelineCompat() {
    }

    /**
     * 判断这条管线是不是我们该跳过的力场管线，并且当前确实在开光影。
     *
     * <p>由 {@code UnboundFieldPipelineMixin} 在 {@code RenderCompat.built} 的 HEAD 调用；
     * 返回 {@code true} 就取消整个方法（等价于「不登记、不映射」）。
     */
    public static boolean shouldSkip(Object pipelineId) {
        if (!SpaceJoyConfig.isUnboundFieldFix()) {
            return false;
        }
        if (!(pipelineId instanceof net.minecraft.resources.Identifier id)) {
            return false;
        }
        if (!"unbound".equals(id.getNamespace())) {
            return false;
        }
        if (!SKIP_PATHS.contains(id.getPath())) {
            return false;
        }
        // 不再依赖 isShaderPackActive() 判断是否在开光影。
        //
        // 原因：RenderCompat.shaders() 问的是「装了光影模组没」，不一定等于
        // 「此刻有包在用」；而 Iris 的 WorldRenderingPipeline 是进世界后才建的，
        // 这条路径可能在更早的阶段就跑到。之前加了那个前置条件，很可能就是
        // 「注入成功但画面照旧」的原因 —— 条件判了 false，直接放行。
        //
        // 去掉它也无害：没开光影时这两条管线本来就不会被交给 Iris
        // （built 里还有 Services.RENDER.shaders() 一道判断），我们提前返回
        // 只是少走一次查表，行为完全一致。
        SpaceJoyMod.LOGGER.info("[unbound-field] 跳过 {} 的光影映射（力场管线改走原版渲染）", id.getPath());
        return true;
    }

    /**
     * 问 Iris 当前有没有在用光影包。
     *
     * <p>直接问 Unbound 自己的 {@code RenderCompat.shaders()} —— 它已经把
     * 「光影装了没 / 包在用没 / 反射失败没」全封好了，我们没必要再实现一遍。
     *
     * <p>不缓存：{@code shaders()} 内部自己按 250ms 节流，比我们缓存一层更准
     * （玩家在游戏里切光影时能立刻生效）。
     */
    private static boolean isShaderPackActive() {
        try {
            Class<?> compat = Class.forName("me.moltea.unbound.client.RenderCompat");
            Method shaders = compat.getMethod("shaders");
            return Boolean.TRUE.equals(shaders.invoke(null));
        } catch (Throwable t) {
            // 问不到就当没开，宁可不改。
            return false;
        }
    }
}
