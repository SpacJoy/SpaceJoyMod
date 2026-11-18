package net.spacejoy.mod.compat.iris;

import java.util.Set;

import net.spacejoy.mod.SpaceJoyMod;
import net.spacejoy.mod.config.SpaceJoyConfig;

/**
 * 让 Unbound 那批「发光特效」管线在开光影时不交给 Iris，改走原版渲染。
 *
 * <h2>现象</h2>
 * 主世界开光影后，飞船力场光柱、飞船的射线/光柱、BOSS 光束会炸成一片粉紫/绿色放射条纹
 * 并伴随白爆。关掉光影完全正常。去外太空或其他星球（那些维度没有光影生效）也不出现。
 *
 * <h2>根因</h2>
 * Unbound 有一批自成体系的发光特效管线，全部登记成
 * {@code RenderCompat.Program.EMISSIVE_ENTITIES}：
 * <pre>
 * boss_beam_glow / boss_beam_body / boss_beam_shade
 * ray_glow / ray_body
 * field_glow / field_tint
 * </pre>
 * 光影下 Iris 的 {@code ShaderKey.findBestMatch} 把它们解析成
 * {@code ENTITIES_EYES_TRANS}，日志里是：
 * <pre>
 * Found fine program match for unbound:pipeline/ray_glow: ENTITIES_EYES_TRANS
 * </pre>
 *
 * <p><b>{@code fine} 是最低一档有效匹配，不是"很好"</b>。{@code findBestMatch} 的档位从高到低是：
 * <ul>
 *   <li>{@code perfect} —— program + vertexFormat + alphaTest 全中</li>
 *   <li>{@code okay} —— program + vertexFormat 匹配</li>
 *   <li><b>{@code fine} —— 只有 program 匹配，<u>顶点格式对不上</u></b></li>
 *   <li>{@code *decent*} —— 只有 program 匹配（连 alphaTest 也不管）</li>
 * </ul>
 * 所以 {@code fine} 恰恰说明 <b>Iris 把 Unbound 的顶点数据交给了一个格式不兼容的 shader</b>：
 * 位置/UV/颜色被按错误偏移读取，于是渲染出一条条放射状的彩色错位线。
 *
 * <p>对照组很能说明问题：同一次日志里 {@code space_sky} 那批报的是 {@code okay}（格式匹配），
 * 画面也正常；只有上面这 7 条报 {@code fine}。
 *
 * <h2>修法</h2>
 * 在 Unbound 把管线登记给 Iris 的入口（{@code RenderCompat.built}）拦一道，
 * 开光影时对这 7 条直接 {@code ci.cancel()} —— 不登记，Iris 就不会拿错 shader 套上去，
 * 管线按原版路径渲染。
 *
 * <p>为什么不是「让 Iris 选个别的 shader」：这些管线是 Unbound 自己写的特效几何
 * （力场网格、光束、射线），顶点布局是它自己的，光影包提供的任何 entity/particle shader
 * 都对不上。唯一正确的做法就是<b>别让光影包碰它们</b>。
 *
 * <p>为什么在 {@code built} 而不是 {@code assign}：{@code assign} 的第三个参数是
 * {@code RenderCompat$Program}，这个类型本工程编译期拿不到（没把 18MB 的 Unbound 整包
 * 加进 compileOnly），只能写 {@code Object}，而 Mixin 要求注入方法的参数类型
 * <b>精确匹配</b>，写错就是 {@code InvalidInjectionException}。{@code built(Identifier, Object)}
 * 两个参数都是原版类型，能精确写出来。
 */
public final class UnboundFieldPipelineCompat {

    /**
     * 开光影时要跳过的管线 path。
     *
     * <p>全部取自 {@code RenderCompat.PROGRAMS} 里映射到 {@code EMISSIVE_ENTITIES} 的那批
     * （反汇编 {@code RenderCompat} 静态块逐条核对过，共 7 条）。
     *
     * <p>前缀写作 {@code pipeline/}，与 map 的键格式一致（{@code built} 收到的是
     * {@code Identifier.getPath()}，形如 {@code pipeline/field_glow}）。
     */
    private static final Set<String> SKIP_PATHS = Set.of(
            // 飞船力场
            "pipeline/field_glow",
            "pipeline/field_tint",
            // 飞船射线 / 光柱
            "pipeline/ray_glow",
            "pipeline/ray_body",
            // BOSS 光束
            "pipeline/boss_beam_glow",
            "pipeline/boss_beam_body",
            "pipeline/boss_beam_shade"
    );

    private UnboundFieldPipelineCompat() {
    }

    /**
     * 判断这条管线是不是我们该跳过的。由
     * {@code UnboundFieldPipelineMixin} 在 {@code RenderCompat.built} 的 HEAD 调用。
     *
     * <p>不判断「当前是否真的开了光影」：这些管线在没开光影时本来就不会被交给 Iris
     * （{@code built} 内部还有一道 {@code Services.RENDER.shaders()} 判断），
     * 我们提前返回只是少走一次查表，行为完全一致。
     * 之前加过那个前置条件，结果 {@code RenderCompat.shaders()} 的语义是
     * 「装了光影模组没」而非「此刻有包在用」，把修复判成了不生效。
     *
     * @param location 管线 id（{@code RenderCompat.built} 收到的第一个参数）
     */
    public static boolean shouldSkip(Object location) {
        if (!SpaceJoyConfig.isUnboundFieldFix()) {
            return false;
        }
        if (!(location instanceof net.minecraft.resources.Identifier id)) {
            return false;
        }
        if (!"unbound".equals(id.getNamespace())) {
            return false;
        }
        if (!SKIP_PATHS.contains(id.getPath())) {
            return false;
        }
        SpaceJoyMod.LOGGER.info("[unbound-field] 跳过 {} 的光影映射（改走原版渲染）", id.getPath());
        return true;
    }
}
